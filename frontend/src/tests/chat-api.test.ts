import { describe, it, expect, vi, beforeEach } from 'vitest';

vi.mock('$app/env/public', () => ({
	PUBLIC_CHAT_API_URL: 'http://localhost:8080',
	PUBLIC_AUTH_API_URL: 'http://localhost:8081',
	PUBLIC_AUTH_UI_URL: 'http://localhost:3000'
}));

import { createChat, sendMessage, fetchChats, fetchMessages, fetchChanges, getImage, clearImageCache } from '$lib/api/chat';

beforeEach(() => {
	vi.restoreAllMocks();
});

describe('Chat API - Create Chat', () => {
	it('sends POST with correct headers and body', async () => {
		const mockChat = { id: 'chat-1', name: 'New Chat' };
		vi.spyOn(global, 'fetch').mockResolvedValue({
			ok: true,
			json: () => Promise.resolve(mockChat)
		} as Response);

		const result = await createChat('my-token', { name: 'New Chat' });

		expect(fetch).toHaveBeenCalledWith('http://localhost:8080/api/chats', {
			method: 'POST',
			headers: {
				'Content-Type': 'application/json',
				'Authorization': 'Bearer my-token'
			},
			body: JSON.stringify({ name: 'New Chat' }),
			signal: expect.any(AbortSignal)
		});
		expect(result).toEqual(mockChat);
	});

	it('throws on non-ok response', async () => {
		vi.spyOn(global, 'fetch').mockResolvedValue({
			ok: false,
			status: 403
		} as Response);

		await expect(createChat('token', { name: 'Chat' }))
			.rejects.toThrow('Failed to create chat: 403');
	});

	it('throws on network error', async () => {
		vi.spyOn(global, 'fetch').mockRejectedValue(new Error('Network error'));

		await expect(createChat('token', { name: 'Chat' }))
			.rejects.toThrow('Network error');
	});
});

describe('Chat API - Send Message', () => {
	it('sends POST with message body', async () => {
		const mockMessage = {
			id: 'msg-1',
			chatId: 'chat-1',
			userId: 'user-1',
			username: 'TestUser',
			message: 'Hello!',
			createdAt: '2024-01-01T00:00:00Z'
		};
		vi.spyOn(global, 'fetch').mockResolvedValue({
			ok: true,
			json: () => Promise.resolve(mockMessage)
		} as Response);

		const result = await sendMessage('my-token', 'chat-1', { id: 'm1', message: 'Hello!' });

		expect(fetch).toHaveBeenCalledWith('http://localhost:8080/api/chats/chat-1/messages', {
			method: 'POST',
			headers: {
				'Content-Type': 'application/json',
				'Authorization': 'Bearer my-token'
			},
			body: JSON.stringify({ id: 'm1', message: 'Hello!' }),
			signal: expect.any(AbortSignal)
		});
		expect(result).toEqual(mockMessage);
	});

	it('throws on non-ok response', async () => {
		vi.spyOn(global, 'fetch').mockResolvedValue({
			ok: false,
			status: 401
		} as Response);

		await expect(sendMessage('token', 'chat-1', { id: 'm1', message: 'Hi' }))
			.rejects.toThrow('Failed to send message: 401');
	});

	it('sends message with image references', async () => {
		vi.spyOn(global, 'fetch').mockResolvedValue({
			ok: true,
			json: () => Promise.resolve({ id: 'msg-2' })
		} as Response);

		await sendMessage('token', 'chat-1', { id: 'm1', message: 'Check this\nimage:img-123' });

		expect(fetch).toHaveBeenCalledWith(
			'http://localhost:8080/api/chats/chat-1/messages',
			expect.objectContaining({
				body: JSON.stringify({ id: 'm1', message: 'Check this\nimage:img-123' })
			})
		);
	});
});

describe('Chat API - Reading messages', () => {
	function answer(body: unknown) {
		vi.spyOn(global, 'fetch').mockResolvedValue({ ok: true, json: () => Promise.resolve(body) } as Response);
	}

	it('fetches the newest messages, or those before a number', async () => {
		answer({ messages: [], version: 0, hasMore: false });

		await fetchMessages('token', 'chat-1');
		await fetchMessages('token', 'chat-1', 42, 20);

		expect(vi.mocked(fetch).mock.calls.map(([url]) => url)).toEqual([
			'http://localhost:8080/api/chats/chat-1/messages?limit=50',
			'http://localhost:8080/api/chats/chat-1/messages?limit=20&before=42'
		]);
	});

	it('fetches what changed after a number', async () => {
		answer({ messages: [], version: 7, tooMany: false });

		expect(await fetchChanges('token', 'chat-1', 0)).toEqual({ messages: [], version: 7, tooMany: false });
		expect(fetch).toHaveBeenCalledWith('http://localhost:8080/api/chats/chat-1/messages/changes?after=0', expect.anything());
	});

	it('says which status a request failed with', async () => {
		vi.spyOn(global, 'fetch').mockResolvedValue({ ok: false, status: 403 } as Response);

		await expect(fetchMessages('token', 'chat-1')).rejects.toMatchObject({ message: 'Failed to fetch messages: 403', status: 403 });
	});

	it('reads again after a server error, but does not send again by itself', async () => {
		vi.useFakeTimers();
		const failed = { ok: false, status: 502 } as Response;
		vi.spyOn(global, 'fetch').mockResolvedValueOnce(failed)
			.mockResolvedValueOnce({ ok: true, json: () => Promise.resolve([]) } as Response).mockResolvedValue(failed);

		const chats = fetchChats('token');
		await vi.runAllTimersAsync();
		expect(await chats).toEqual([]);
		expect(fetch).toHaveBeenCalledTimes(2);

		await expect(sendMessage('token', 'chat-1', { id: 'm1', message: 'hi' })).rejects.toThrow('502');
		expect(fetch).toHaveBeenCalledTimes(3);
		vi.useRealTimers();
	});
});

describe('Chat API - Image cache', () => {
	const response = (name = 'a.png') => ({
		ok: true,
		headers: new Headers({ 'Content-Disposition': `inline; filename*=UTF-8''${encodeURIComponent(name)}` }),
		blob: async () => new Blob(['hi'], { type: 'image/png' })
	}) as unknown as Response;
	const image = (id: string) => ({ id, src: 'data:image/png;base64,aGk=', filename: 'a.png' });

	beforeEach(() => {
		clearImageCache();
	});

	it('downloads an image once and reuses it', async () => {
		vi.spyOn(global, 'fetch').mockResolvedValue(response());

		const first = await getImage('token', 'img-1');
		const second = await getImage('token', 'img-1');

		expect(fetch).toHaveBeenCalledTimes(1);
		expect(second).toBe(first);
	});

	it('gets the content and the original name from the response', async () => {
		vi.spyOn(global, 'fetch').mockResolvedValue(response('férias; 1.png'));

		expect(await getImage('token', 'img-1')).toEqual({ ...image('img-1'), filename: 'férias; 1.png' });
	});

	it('shares one request between callers that ask at the same time', async () => {
		vi.spyOn(global, 'fetch').mockResolvedValue(response());

		await Promise.all([getImage('token', 'img-1'), getImage('token', 'img-1')]);

		expect(fetch).toHaveBeenCalledTimes(1);
	});

	it('does not keep failed requests, so the next call retries', async () => {
		vi.spyOn(global, 'fetch')
			.mockResolvedValueOnce({ ok: false, status: 404 } as Response)
			.mockResolvedValueOnce(response());

		await expect(getImage('token', 'img-1')).rejects.toThrow();
		await expect(getImage('token', 'img-1')).resolves.toEqual(image('img-1'));
		expect(fetch).toHaveBeenCalledTimes(2);
	});

	it('downloads again after the cache is cleared (sign-out)', async () => {
		vi.spyOn(global, 'fetch').mockImplementation(async () => response());

		await getImage('token', 'img-1');
		clearImageCache();
		await getImage('token', 'img-1');

		expect(fetch).toHaveBeenCalledTimes(2);
	});

	it('drops the least recently used image beyond 50', async () => {
		vi.spyOn(global, 'fetch').mockImplementation(async () => response());

		for (let i = 0; i <= 50; i++) {
			await getImage('token', `img-${i}`);
		}
		expect(fetch).toHaveBeenCalledTimes(51);

		await getImage('token', 'img-50');
		expect(fetch).toHaveBeenCalledTimes(51);
		await getImage('token', 'img-0');
		expect(fetch).toHaveBeenCalledTimes(52);
	});
});
