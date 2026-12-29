/**
 * On phones the back gesture is how people reach for the chat list, so the list is kept
 * directly behind an open chat in the history.
 */

import { goto } from '$app/navigation';
import { resolve } from '$app/paths';
import { page } from '$app/state';

export function isMobileScreen(): boolean {
	return window.matchMedia('(max-width: 768px)').matches;
}

export function openChat(chatId: string): Promise<void> {
	const href = resolve('/(app)/chat/[chatId]', { chatId });

	// Switching chats replaces the open one, so back still leads to the list.
	if (isMobileScreen() && page.params.chatId) {
		return goto(href, { replaceState: true, state: { listBehind: !!page.state.listBehind } });
	}
	return goto(href, { state: { listBehind: page.url.pathname === resolve('/(app)') } });
}

let goingBack = false;

export function goToList(): void {
	if (!page.state.listBehind) {
		goto(resolve('/(app)'), { replaceState: true });
		return;
	}
	// Deleting or leaving a chat asks twice, and a second step back would pass the list.
	if (goingBack) return;
	goingBack = true;
	window.addEventListener('popstate', () => (goingBack = false), { once: true });
	history.back();
}

/** For a chat opened straight from a notification or link, which has no list behind it. */
export async function ensureListBehind(): Promise<void> {
	const chatId = page.params.chatId;
	if (!chatId || page.state.listBehind || !isMobileScreen()) return;

	await goto(resolve('/(app)'), { replaceState: true });
	await openChat(chatId);
}
