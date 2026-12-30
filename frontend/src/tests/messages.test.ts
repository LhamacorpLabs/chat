import { describe, expect, it, vi } from 'vitest';
import { fetchSince, mergeMessages } from '$lib/messages';
import type { Message, PagedMessageResponse } from '$lib/types/chat';

function message(id: string, extra: Partial<Message> = {}): Message {
	return {
		id,
		chatId: 'c',
		userId: 'u',
		username: 'demo',
		message: id,
		createdAt: '2026-01-01T00:00:30.000Z',
		...extra
	};
}

function page(ids: string[], hasMore: boolean): PagedMessageResponse {
	return { messages: ids.map(id => message(id)), nextCursor: ids.at(-1) ?? null, prevCursor: ids[0] ?? null, hasMore };
}

describe('mergeMessages', () => {
	it('keeps id order and drops duplicates', () => {
		const merged = mergeMessages([message('1'), message('3')], [message('2'), message('3')]);
		expect(merged.map(m => m.id)).toEqual(['1', '2', '3']);
	});

	it('takes new content and keeps fields the incoming copy lacks', () => {
		const current = [message('1', { reactions: [] })];
		const [merged] = mergeMessages(current, [message('1', { message: 'edited' })]);
		expect(merged.message).toBe('edited');
		expect(merged.reactions).toEqual([]);
	});
});

describe('fetchSince', () => {
	it('starts before the newest message and pages until done', async () => {
		const fetchAfter = vi.fn()
			.mockResolvedValueOnce(page(['2', '1'], true))
			.mockResolvedValueOnce(page(['3'], false));

		const found = await fetchSince(message('1'), fetchAfter);

		expect(found?.map(m => m.id)).toEqual(['1', '2', '3']);
		expect(fetchAfter.mock.calls).toEqual([['2026-01-01T00:00:20.000Z'], ['2']]);
	});

	it('gives up when there is too much to page through', async () => {
		const fetchAfter = vi.fn().mockResolvedValue(page(['2'], true));
		expect(await fetchSince(message('1'), fetchAfter)).toBeNull();
	});
});
