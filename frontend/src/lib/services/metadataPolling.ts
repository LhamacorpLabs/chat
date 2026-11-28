import { get } from 'svelte/store';
import { fetchChats } from '../api/chat.js';
import { applyRefreshedChats, chatListVersion } from '../stores/chat.js';
import { chatNotifications } from '../stores/chatNotifications.js';
import { authStore, checkAndRefreshToken } from '../stores/auth.js';

interface MetadataPollingService {
	start: () => void;
	stop: () => void;
	isRunning: () => boolean;
}

// One request for every chat the user is in: updates unread state, and picks up chats
// and members added or removed from another window or device.
function createMetadataPollingService(): MetadataPollingService {
	let intervalId: number | null = null;
	let isPolling = false;

	const POLL_INTERVAL = 10000; // 10 seconds

	function stop() {
		isPolling = false;
		if (intervalId !== null) {
			clearInterval(intervalId);
			intervalId = null;
		}
	}

	async function poll() {
		if (!isPolling) return;

		const tokenRefreshed = await checkAndRefreshToken();
		if (!tokenRefreshed) {
			stop();
			return;
		}

		const token = get(authStore).token;
		if (!token) return;

		const versionAtStart = chatListVersion();
		let chats;
		try {
			chats = await fetchChats(token);
		} catch (error) {
			console.warn('Failed to refresh chats:', error);
			return;
		}
		if (!isPolling) return;

		chatNotifications.checkForUpdates(chats);
		applyRefreshedChats(chats, versionAtStart);
	}

	return {
		start: () => {
			if (isPolling) return;
			isPolling = true;
			poll();
			intervalId = window.setInterval(poll, POLL_INTERVAL);
		},
		stop,
		isRunning: () => isPolling
	};
}

export const metadataPollingService = createMetadataPollingService();
