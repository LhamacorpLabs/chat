/**
 * Notifications that arrive while the app is closed (Web Push). On iPhone and iPad they only
 * exist in the app added to the Home Screen; the desktop app keeps its own notifications.
 */
import { writable, get } from 'svelte/store';
import { fetchPushKey, savePushSubscription, deletePushSubscription } from '../api/push';
import { chatMuteStore } from './chatMute';

export type PushStatus = 'unavailable' | 'off' | 'on' | 'blocked';

export const pushStatus = writable<PushStatus>('unavailable');

let serverKey: string | null = null;

function isSupported(): boolean {
	return typeof window !== 'undefined'
		&& /^https?:$/.test(location.protocol)
		&& 'serviceWorker' in navigator
		&& 'PushManager' in window
		&& 'Notification' in window;
}

// There is no registration in development, where `ready` would never resolve.
async function getRegistration(): Promise<ServiceWorkerRegistration | null> {
	if (!isSupported() || !(await navigator.serviceWorker.getRegistration())) return null;
	return navigator.serviceWorker.ready;
}

function decodeKey(key: string): Uint8Array<ArrayBuffer> {
	const binary = atob(key.replace(/-/g, '+').replace(/_/g, '/'));
	return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}

function hasKey(subscription: PushSubscription, key: string): boolean {
	const current = new Uint8Array(subscription.options.applicationServerKey ?? new ArrayBuffer(0));
	const expected = decodeKey(key);
	return current.length === expected.length && current.every((byte, i) => byte === expected[i]);
}

/** Brings the server up to date with this device; call once signed in. */
export async function syncPush(token: string): Promise<void> {
	try {
		const registration = await getRegistration();
		if (!registration) return;

		serverKey = await fetchPushKey(token);
		if (!serverKey) return pushStatus.set('unavailable');
		if (Notification.permission === 'denied') return pushStatus.set('blocked');

		let subscription = await registration.pushManager.getSubscription();
		if (!subscription) return pushStatus.set('off');

		// The server's keys changed, so the old subscription can't be used anymore.
		if (!hasKey(subscription, serverKey)) {
			await subscription.unsubscribe();
			subscription = await registration.pushManager.subscribe({
				userVisibleOnly: true,
				applicationServerKey: decodeKey(serverKey)
			});
		}

		await savePushSubscription(token, subscription, chatMuteStore.getMutedChats());
		pushStatus.set('on');
	} catch (error) {
		console.warn('Could not set up push notifications:', error);
	}
}

/** Must be called straight from a tap: iOS refuses to show the permission prompt otherwise. */
export async function enablePush(token: string): Promise<void> {
	try {
		if (!serverKey) return;
		if ((await Notification.requestPermission()) !== 'granted') {
			pushStatus.set(Notification.permission === 'denied' ? 'blocked' : 'off');
			return;
		}

		const registration = await getRegistration();
		if (!registration) return;

		const subscription = await registration.pushManager.subscribe({
			userVisibleOnly: true,
			applicationServerKey: decodeKey(serverKey)
		});
		await savePushSubscription(token, subscription, chatMuteStore.getMutedChats());
		pushStatus.set('on');
	} catch (error) {
		console.warn('Could not enable push notifications:', error);
	}
}

/** Stops notifications on this device. Without a token the server learns it from the push service. */
export async function disablePush(token?: string | null): Promise<void> {
	try {
		const registration = await getRegistration();
		const subscription = await registration?.pushManager.getSubscription();
		if (!subscription) return;

		await subscription.unsubscribe();
		pushStatus.set('off');
		if (token) await deletePushSubscription(token, subscription.endpoint);
	} catch (error) {
		console.warn('Could not disable push notifications:', error);
	}
}

/** Re-sends the subscription when chats are muted or unmuted, as the server does the filtering. */
export function watchMutedChats(getToken: () => Promise<string | null>): () => void {
	let previous = chatMuteStore.getMutedChats().join();
	return chatMuteStore.subscribe(async () => {
		const muted = chatMuteStore.getMutedChats().join();
		if (muted === previous || get(pushStatus) !== 'on') return;
		previous = muted;

		const token = await getToken();
		if (token) await syncPush(token);
	});
}
