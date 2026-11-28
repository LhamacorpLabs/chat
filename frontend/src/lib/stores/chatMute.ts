import { writable, get } from 'svelte/store';
import { loadPersisted, savePersisted } from '../utils/localJsonStore.js';

interface ChatMuteState {
	mutedChats: Record<string, boolean>;
}

const STORAGE_KEY = 'chat-mute-settings';

function loadFromStorage(): ChatMuteState {
	const stored = loadPersisted<Partial<ChatMuteState>>(STORAGE_KEY, {});
	return { mutedChats: stored.mutedChats || {} };
}

const store = writable<ChatMuteState>(loadFromStorage());

function setState(next: (state: ChatMuteState) => ChatMuteState) {
	store.update(state => {
		const newState = next(state);
		savePersisted(STORAGE_KEY, newState);
		return newState;
	});
}

function setMuted(chatId: string, muted: (current: boolean) => boolean) {
	setState(state => ({
		...state,
		mutedChats: { ...state.mutedChats, [chatId]: muted(!!state.mutedChats[chatId]) }
	}));
}

export const chatMuteStore = {
	subscribe: store.subscribe,
	toggleMute: (chatId: string) => setMuted(chatId, current => !current),
	muteChat: (chatId: string) => setMuted(chatId, () => true),
	unmuteChat: (chatId: string) => setMuted(chatId, () => false),
	isMuted: (chatId: string): boolean => get(store).mutedChats[chatId] || false,
	getMutedChats: (): string[] =>
		Object.entries(get(store).mutedChats)
			.filter(([, isMuted]) => isMuted)
			.map(([chatId]) => chatId),
	clear: () => setState(() => ({ mutedChats: {} }))
};
