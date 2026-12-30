import { describe, it, expect, vi, beforeEach } from 'vitest';
import { get } from 'svelte/store';
import type { Chat } from '$lib/types/chat';

vi.mock('$app/env/public', () => ({
	PUBLIC_CHAT_API_URL: 'http://localhost:8080'
}));

const mockFetchChats = vi.fn();
const mockCreateChat = vi.fn();
const mockDeleteChat = vi.fn();
const mockLeaveChat = vi.fn();

vi.mock('$lib/api/chat', () => ({
	fetchChats: (...args: any[]) => mockFetchChats(...args),
	createChat: (...args: any[]) => mockCreateChat(...args),
	deleteChat: (...args: any[]) => mockDeleteChat(...args),
	leaveChat: (...args: any[]) => mockLeaveChat(...args)
}));

import { chatStore, fetchChats, createChat, deleteChat, leaveChat, clearChats, applyRefreshedChats, chatListVersion } from '$lib/stores/chat';

beforeEach(() => {
	clearChats();
	vi.clearAllMocks();
});

describe('Chat Store - Create Chat', () => {
	it('sets isCreating while creating', async () => {
		mockCreateChat.mockImplementation(() => new Promise(() => {}));

		createChat('token', { name: 'Test Chat' });

		expect(get(chatStore).isCreating).toBe(true);
		expect(get(chatStore).error).toBeNull();
	});

	it('adds new chat to store on success', async () => {
		const newChat = {
			id: 'chat-1',
			name: 'Test Chat',
			members: [{ id: 'user-1', name: 'User' }],
			createdBy: 'user-1',
			createdAt: '2024-01-01T00:00:00Z',
			updatedAt: '2024-01-01T00:00:00Z',
			lastMessageAt: null, version: 0
		};
		mockCreateChat.mockResolvedValue(newChat);

		const result = await createChat('token', { name: 'Test Chat' });

		expect(result).toEqual(newChat);
		expect(get(chatStore).chats).toHaveLength(1);
		expect(get(chatStore).chats[0]).toEqual(newChat);
		expect(get(chatStore).isCreating).toBe(false);
		expect(get(chatStore).error).toBeNull();
	});

	it('sets error on failure', async () => {
		mockCreateChat.mockRejectedValue(new Error('Network error'));

		const result = await createChat('token', { name: 'Test Chat' });

		expect(result).toBeNull();
		expect(get(chatStore).chats).toHaveLength(0);
		expect(get(chatStore).isCreating).toBe(false);
		expect(get(chatStore).error).toBe('Network error');
	});

	it('passes token and chat data to API', async () => {
		mockCreateChat.mockResolvedValue({ id: '1', name: 'My Chat' });

		await createChat('my-token', { name: 'My Chat' });

		expect(mockCreateChat).toHaveBeenCalledWith('my-token', { name: 'My Chat' });
	});

	it('appends to existing chats', async () => {
		const existingChat = {
			id: 'chat-0',
			name: 'Existing',
			members: [],
			createdBy: 'user-1',
			createdAt: '2024-01-01T00:00:00Z',
			updatedAt: '2024-01-01T00:00:00Z',
			lastMessageAt: null, version: 0
		};
		mockFetchChats.mockResolvedValue([existingChat]);
		await fetchChats('token');

		const newChat = { ...existingChat, id: 'chat-1', name: 'New Chat' };
		mockCreateChat.mockResolvedValue(newChat);
		await createChat('token', { name: 'New Chat' });

		expect(get(chatStore).chats).toHaveLength(2);
		expect(get(chatStore).chats[1].name).toBe('New Chat');
	});
});

describe('Chat Store - Fetch Chats', () => {
	it('sets isLoading while fetching', async () => {
		mockFetchChats.mockImplementation(() => new Promise(() => {}));

		fetchChats('token');

		expect(get(chatStore).isLoading).toBe(true);
	});

	it('populates chats on success', async () => {
		const chats = [
			{ id: '1', name: 'Chat 1', members: [], createdBy: 'u1', createdAt: '', updatedAt: '', lastMessageAt: null, version: 0 },
			{ id: '2', name: 'Chat 2', members: [], createdBy: 'u1', createdAt: '', updatedAt: '', lastMessageAt: null, version: 0 }
		];
		mockFetchChats.mockResolvedValue(chats);

		await fetchChats('token');

		expect(get(chatStore).chats).toHaveLength(2);
		expect(get(chatStore).isLoading).toBe(false);
	});

	it('sets error on failure', async () => {
		mockFetchChats.mockRejectedValue(new Error('Unauthorized'));

		await fetchChats('token');

		expect(get(chatStore).error).toBe('Unauthorized');
		expect(get(chatStore).isLoading).toBe(false);
	});

	it('silent mode does not show loading or errors', async () => {
		mockFetchChats.mockRejectedValue(new Error('Fail'));

		await fetchChats('token', true);

		expect(get(chatStore).isLoading).toBe(false);
		expect(get(chatStore).error).toBeNull();
	});
});

describe('Chat Store - Delete Chat', () => {
	it('removes chat from store on success', async () => {
		mockFetchChats.mockResolvedValue([
			{ id: '1', name: 'Chat 1', members: [], createdBy: 'u1', createdAt: '', updatedAt: '', lastMessageAt: null, version: 0 },
			{ id: '2', name: 'Chat 2', members: [], createdBy: 'u1', createdAt: '', updatedAt: '', lastMessageAt: null, version: 0 }
		]);
		await fetchChats('token');
		mockDeleteChat.mockResolvedValue(undefined);

		const result = await deleteChat('token', '1');

		expect(result).toBe(true);
		expect(get(chatStore).chats).toHaveLength(1);
		expect(get(chatStore).chats[0].id).toBe('2');
	});

	it('sets error on failure', async () => {
		mockDeleteChat.mockRejectedValue(new Error('Forbidden'));

		const result = await deleteChat('token', '1');

		expect(result).toBe(false);
		expect(get(chatStore).error).toBe('Forbidden');
	});
});

describe('Chat Store - Leave Chat', () => {
	it('removes chat from store on success', async () => {
		mockFetchChats.mockResolvedValue([
			{ id: '1', name: 'Chat 1', members: [], createdBy: 'u1', createdAt: '', updatedAt: '', lastMessageAt: null, version: 0 },
			{ id: '2', name: 'Chat 2', members: [], createdBy: 'u1', createdAt: '', updatedAt: '', lastMessageAt: null, version: 0 }
		]);
		await fetchChats('token');
		mockLeaveChat.mockResolvedValue(undefined);

		const result = await leaveChat('token', '1', 'u2');

		expect(result).toBe(true);
		expect(mockLeaveChat).toHaveBeenCalledWith('token', '1', 'u2');
		expect(get(chatStore).chats.map(chat => chat.id)).toEqual(['2']);
	});

	it('keeps the chat and sets error on failure', async () => {
		mockFetchChats.mockResolvedValue([
			{ id: '1', name: 'Chat 1', members: [], createdBy: 'u1', createdAt: '', updatedAt: '', lastMessageAt: null, version: 0 }
		]);
		await fetchChats('token');
		mockLeaveChat.mockRejectedValue(new Error('Failed to leave chat: 500'));

		const result = await leaveChat('token', '1', 'u2');

		expect(result).toBe(false);
		expect(get(chatStore).chats).toHaveLength(1);
		expect(get(chatStore).error).toBe('Failed to leave chat: 500');
	});
});

describe('Chat Store - Background refresh', () => {
	const chat = (id: string, members: string[] = ['u1']): Chat => ({
		id, name: id, members: members.map(m => ({ id: m, name: m })), createdBy: 'u1', createdAt: '', updatedAt: '', lastMessageAt: null, version: 0
	});

	it('applies new chats and member changes', () => {
		applyRefreshedChats([chat('c1'), chat('c2', ['u1', 'u2'])], chatListVersion());

		expect(get(chatStore).chats.map(c => c.id)).toEqual(['c1', 'c2']);
		expect(get(chatStore).chats[1].members).toHaveLength(2);
	});

	it('does not notify subscribers when nothing changed', () => {
		applyRefreshedChats([chat('c1')], chatListVersion());
		const listener = vi.fn();
		const unsubscribe = chatStore.subscribe(listener);
		listener.mockClear();

		applyRefreshedChats([chat('c1')], chatListVersion());

		expect(listener).not.toHaveBeenCalled();
		unsubscribe();
	});

	it('ignores a refresh that started before this window deleted a chat', async () => {
		mockFetchChats.mockResolvedValue([chat('c1'), chat('c2')]);
		await fetchChats('token');
		const versionAtStart = chatListVersion();

		mockDeleteChat.mockResolvedValue(undefined);
		await deleteChat('token', 'c2');
		applyRefreshedChats([chat('c1'), chat('c2')], versionAtStart);

		expect(get(chatStore).chats.map(c => c.id)).toEqual(['c1']);
	});
});
