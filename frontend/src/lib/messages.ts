import type { Message, PagedMessageResponse } from '$lib/types/chat';

// A message can be saved a little after a newer one, so catching up starts this far back.
const CATCH_UP_OVERLAP_MS = 10_000;
const CATCH_UP_MAX_PAGES = 10;

// Adds or updates messages by id and keeps them in id (send) order. Fields the incoming copy
// lacks, such as reactions on a realtime message, are kept.
export function mergeMessages(current: Message[], incoming: Message[]): Message[] {
	const byId = new Map(current.map(message => [message.id, message]));
	for (const message of incoming) {
		byId.set(message.id, { ...byId.get(message.id), ...message });
	}
	return [...byId.values()].sort((a, b) => (a.id < b.id ? -1 : a.id > b.id ? 1 : 0));
}

// Everything sent since `newest` (plus the overlap), oldest first. Returns null if that is
// too much to page through, so the caller should start over from the latest page.
export async function fetchSince(
	newest: Message,
	fetchAfter: (cursor: string) => Promise<PagedMessageResponse>
): Promise<Message[] | null> {
	let cursor = new Date(Date.parse(newest.createdAt) - CATCH_UP_OVERLAP_MS).toISOString();
	const found: Message[] = [];

	for (let i = 0; i < CATCH_UP_MAX_PAGES; i++) {
		const page = await fetchAfter(cursor);
		// Pages arrive newest first.
		found.push(...[...page.messages].reverse());
		if (!page.hasMore || !page.prevCursor) return found;
		cursor = page.prevCursor;
	}
	return null;
}
