import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { get } from 'svelte/store';

vi.mock('$app/env/public', () => ({ PUBLIC_CHAT_API_URL: '', PUBLIC_AUTH_API_URL: '', PUBLIC_AUTH_UI_URL: '' }));

const checkAndRefreshToken = vi.fn();
vi.mock('../lib/stores/auth.js', async () => {
	const { writable } = await import('svelte/store');
	return { authStore: writable({ token: 'token' }), checkAndRefreshToken: () => checkAndRefreshToken(), refreshToken: vi.fn() };
});
const fetchChats = vi.fn();
vi.mock('../lib/api/chat.js', () => ({ fetchChats: () => fetchChats() }));

import { metadataPollingService } from '$lib/services/metadataPolling';
import { refreshedChats } from '$lib/stores/chat';

describe('chat list refresh', () => {
	beforeEach(() => vi.useFakeTimers());
	afterEach(() => {
		metadataPollingService.stop();
		vi.useRealTimers();
	});

	it('goes on after waking up offline with an expired login', async () => {
		const chats = [{ id: 'c', lastMessageAt: null, version: 3 }];
		fetchChats.mockResolvedValue(chats);
		checkAndRefreshToken.mockResolvedValue(false);
		metadataPollingService.start();
		await vi.advanceTimersByTimeAsync(60_000);
		expect(fetchChats).not.toHaveBeenCalled();

		checkAndRefreshToken.mockResolvedValue(true);
		await vi.advanceTimersByTimeAsync(10_000);
		expect(get(refreshedChats)).toEqual(chats);
	});

	it('tells about every refresh, also when nothing changed', async () => {
		const chats = [{ id: 'c', lastMessageAt: null, version: 3 }];
		fetchChats.mockResolvedValue(chats);
		checkAndRefreshToken.mockResolvedValue(true);
		const seen = vi.fn();
		const unsubscribe = refreshedChats.subscribe(seen);
		seen.mockClear();
		metadataPollingService.start();
		await vi.advanceTimersByTimeAsync(20_000);
		unsubscribe();

		expect(seen).toHaveBeenCalledTimes(3);
	});
});
