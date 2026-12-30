import { get } from 'svelte/store';
import type { MqttClient } from 'mqtt';
import type { Message } from '$lib/types/chat';
import { PUBLIC_MQTT_BROKER_URL } from '$app/env/public';
import { authStore, getValidToken } from '$lib/stores/auth';
import { logDebugEvent } from '$lib/stores/debugLog';

const MQTT_BROKER_URL = PUBLIC_MQTT_BROKER_URL || 'ws://localhost:9001';
// Switching chats swaps subscriptions on the open connection; it is closed only once
// nothing has been subscribed for this long (or on sign-out).
const IDLE_DISCONNECT_MS = 60_000;
const RESUBSCRIBE_MS = 5000;

class MqttService {
    private client: MqttClient | null = null;
    private messageHandlers: Map<string, (message: Message) => void> = new Map();
    private subscribedHandlers: Map<string, () => void> = new Map();
    private typingHandlers: Map<string, (username: string) => void> = new Map();
    private pendingConnect: Promise<void> | null = null;
    private idleTimer: ReturnType<typeof setTimeout> | null = null;

    // Reuses the open (or opening) connection. The mqtt library is only loaded here,
    // so it stays out of the chat page's initial bundle.
    connect(token: string): Promise<void> {
        if (this.client?.connected) return Promise.resolve();
        if (this.pendingConnect) return this.pendingConnect;

        const attempt = this.open(token).finally(() => {
            if (this.pendingConnect === attempt) this.pendingConnect = null;
        });
        this.pendingConnect = attempt;
        return attempt;
    }

    private async open(token: string): Promise<void> {
        const { default: mqtt } = await import('mqtt');
        // Signed out (or disconnected) while the library was loading.
        if (!this.pendingConnect || this.client) return;

        return new Promise((resolve, reject) => {
            logDebugEvent('mqtt', 'connect', MQTT_BROKER_URL);

            this.client = mqtt.connect(MQTT_BROKER_URL, {
                reconnectPeriod: 5000,
                // A refused login is retried too: the token may have expired, or the backend be restarting.
                reconnectOnConnackError: true,
                // resubscribeAll() does this, and is told when the broker has confirmed it.
                resubscribe: false,
                connectTimeout: 10000,
                username: token,
                password: token
            });

            this.client.on('connect', () => {
                logDebugEvent('mqtt', 'connected', MQTT_BROKER_URL);
                this.resubscribeAll();
                resolve();
            });

            this.client.on('error', (err) => {
                console.error('MQTT connection error:', err);
                logDebugEvent('mqtt', 'error', MQTT_BROKER_URL, err.message);
                reject(err);
            });

            this.client.on('close', () => {
                logDebugEvent('mqtt', 'close', MQTT_BROKER_URL);
            });

            this.client.on('reconnect', async () => {
                logDebugEvent('mqtt', 'reconnect', MQTT_BROKER_URL);

                // mqtt.js can kick off this reconnect attempt's CONNECT
                // packet before the async getValidToken() below resolves,
                // which otherwise means a token rotated right before a
                // disconnect goes out stale on the first retry (only fixed
                // on the *next* automatic reconnect). Apply whatever token
                // we already have synchronously first, so this attempt gets
                // the best available credentials immediately.
                const cachedToken = get(authStore).token;
                if (cachedToken && this.client) {
                    this.client.options.username = cachedToken;
                    this.client.options.password = cachedToken;
                }

                const freshToken = await getValidToken();
                // Without one the network is probably down: keep trying. Signing out disconnects.
                if (freshToken && this.client) {
                    this.client.options.username = freshToken;
                    this.client.options.password = freshToken;
                }
            });

            this.client.on('message', (topic, payload) => {
                try {
                    const chatId = this.extractChatIdFromTopic(topic);
                    if (!chatId) return;
                    if (topic.endsWith('/typing')) {
                        const { username } = JSON.parse(payload.toString());
                        if (typeof username === 'string') {
                            this.typingHandlers.get(chatId)?.(username);
                        }
                        return;
                    }
                    const message: Message = JSON.parse(payload.toString());
                    this.messageHandlers.get(chatId)?.(message);
                } catch (error) {
                    console.error('Failed to parse MQTT message:', error);
                }
            });
        });
    }

    disconnect() {
        this.clearIdleTimer();
        this.pendingConnect = null;
        if (this.client) {
            logDebugEvent('mqtt', 'disconnect', MQTT_BROKER_URL);
            this.client.end();
            this.client = null;
            this.messageHandlers.clear();
            this.subscribedHandlers.clear();
            this.typingHandlers.clear();
        }
    }

    private clearIdleTimer() {
        if (this.idleTimer) {
            clearTimeout(this.idleTimer);
            this.idleTimer = null;
        }
    }

    private scheduleIdleDisconnect() {
        if (this.messageHandlers.size > 0 || this.typingHandlers.size > 0) return;
        this.clearIdleTimer();
        this.idleTimer = setTimeout(() => this.disconnect(), IDLE_DISCONNECT_MS);
    }

    // onSubscribed runs each time the subscription takes effect (first connect and every
    // reconnect), so the caller can fetch whatever was sent while it wasn't listening.
    subscribeToChat(chatId: string, onMessage: (message: Message) => void, onSubscribed?: () => void): () => void {
        const topic = `chat/${chatId}/messages`;
        this.clearIdleTimer();
        this.messageHandlers.set(chatId, onMessage);
        if (onSubscribed) this.subscribedHandlers.set(chatId, onSubscribed);

        if (this.client?.connected) {
            this.subscribeToMessages(chatId);
        }

        return () => {
            this.messageHandlers.delete(chatId);
            this.subscribedHandlers.delete(chatId);
            if (this.client?.connected) {
                this.client.unsubscribe(topic);
            }
            this.scheduleIdleDisconnect();
        };
    }

    subscribeToTyping(chatId: string, onTyping: (username: string) => void): () => void {
        const topic = `chat/${chatId}/typing`;
        this.clearIdleTimer();
        this.typingHandlers.set(chatId, onTyping);

        if (this.client?.connected) {
            this.client.subscribe(topic);
        }

        return () => {
            this.typingHandlers.delete(chatId);
            if (this.client?.connected) {
                this.client.unsubscribe(topic);
            }
            this.scheduleIdleDisconnect();
        };
    }

    publishTyping(chatId: string, username: string) {
        if (!this.client?.connected) return;
        this.client.publish(`chat/${chatId}/typing`, JSON.stringify({ username }), { qos: 0 });
    }

    private resubscribeAll() {
        if (!this.client?.connected) return;

        for (const chatId of this.typingHandlers.keys()) this.client.subscribe(`chat/${chatId}/typing`);
        for (const chatId of this.messageHandlers.keys()) this.subscribeToMessages(chatId);
    }

    private subscribeToMessages(chatId: string) {
        const topic = `chat/${chatId}/messages`;
        const client = this.client;
        client?.subscribe(topic, { qos: 1 }, (err) => {
            if (!err) {
                this.subscribedHandlers.get(chatId)?.();
                return;
            }
            // The broker asks the backend, which may be restarting. A lost connection subscribes anew.
            setTimeout(() => {
                if (client === this.client && client.connected && this.messageHandlers.has(chatId)) {
                    this.subscribeToMessages(chatId);
                }
            }, RESUBSCRIBE_MS);
        });
    }

    /** Reconnects right away instead of at the next attempt. */
    ensureConnected() {
        if (this.client && !this.client.connected) {
            this.client.reconnect();
        }
    }

    private extractChatIdFromTopic(topic: string): string | null {
        const match = topic.match(/^chat\/(.+)\/(?:messages|typing)$/);
        return match?.[1] ?? null;
    }
}

export const mqttService = new MqttService();

// The connection is authenticated as the signed-in user, so it must not outlive the session.
authStore.subscribe(({ token }) => {
    if (!token) mqttService.disconnect();
});
