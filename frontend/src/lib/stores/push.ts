import { writable, get } from 'svelte/store';
import { fetchPushKey, savePushSubscription } from '../api/push';
import { chatMuteStore } from './chatMute';
import { loadPersisted, savePersisted } from '../utils/localJsonStore';

export const pushOn = writable(false);
export const showPreview = writable(loadPersisted('push-preview', true));
showPreview.subscribe((value) => savePersisted('push-preview', value));

let serverKey: string | null = null;

async function getRegistration(): Promise<ServiceWorkerRegistration | null> {
	if (!('serviceWorker' in navigator) || !('PushManager' in window)) return null;
	if (!(await navigator.serviceWorker.getRegistration())) return null;
	return navigator.serviceWorker.ready;
}

function decodeKey(key: string): Uint8Array<ArrayBuffer> {
	const binary = atob(key.replace(/-/g, '+').replace(/_/g, '/'));
	return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}

async function save(token: string, subscription: PushSubscription): Promise<void> {
	await savePushSubscription(token, subscription, chatMuteStore.getMutedChats(), !get(showPreview));
	pushOn.set(true);
}

export async function syncPush(token: string): Promise<void> {
	try {
		const registration = await getRegistration();
		if (!registration) return;

		serverKey = await fetchPushKey(token);
		const subscription = await registration.pushManager.getSubscription();
		if (subscription) await save(token, subscription);
	} catch (error) {
		console.warn('Could not sync push notifications:', error);
	}
}

export async function enablePush(token: string): Promise<void> {
	try {
		const registration = await getRegistration();
		if (!registration || !serverKey) return;

		await save(token, await registration.pushManager.subscribe({
			userVisibleOnly: true,
			applicationServerKey: decodeKey(serverKey)
		}));
	} catch (error) {
		console.warn('Could not enable push notifications:', error);
	}
}

export async function disablePush(): Promise<void> {
	try {
		const registration = await getRegistration();
		await (await registration?.pushManager.getSubscription())?.unsubscribe();
		pushOn.set(false);
	} catch (error) {
		console.warn('Could not disable push notifications:', error);
	}
}
