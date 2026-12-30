import { get } from 'svelte/store';
import { fetchChats } from '../api/chat.js';
import { applyRefreshedChats, chatListVersion, refreshedChats } from '../stores/chat.js';
import { chatNotifications } from '../stores/chatNotifications.js';
import { authStore, checkAndRefreshToken } from '../stores/auth.js';

interface MetadataPollingService {
	start: () => void;
	stop: () => void;
	isRunning: () => boolean;
}

// One request for every chat the user is in: updates unread state, and picks up chats
// and members added or removed from another window or device. It is also how an open chat
// finds out about messages it wasn't told about live, so it never stops while signed in.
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

		// Without a network the token can't be refreshed: try again at the next poll, however long
		// that takes. When the session has really ended, the user is signed out and this is stopped.
		if (!(await checkAndRefreshToken())) return;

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
		refreshedChats.set(chats);
	}

	// One at a time: on a bad network a request can take longer than the interval.
	let polling = false;
	async function pollOnce() {
		if (polling) return;
		polling = true;
		try {
			await poll();
		} finally {
			polling = false;
		}
	}

	return {
		start: () => {
			if (isPolling) return;
			isPolling = true;
			void pollOnce();
			intervalId = window.setInterval(pollOnce, POLL_INTERVAL);
		},
		stop,
		isRunning: () => isPolling
	};
}

export const metadataPollingService = createMetadataPollingService();
