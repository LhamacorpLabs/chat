import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';

const { goto, page } = vi.hoisted(() => ({
	goto: vi.fn(),
	page: { params: {} as { chatId?: string }, state: {} as { listBehind?: boolean }, url: new URL('http://localhost/') }
}));
vi.mock('$app/navigation', () => ({ goto }));
vi.mock('$app/paths', () => ({
	resolve: (route: string, params?: { chatId: string }) => (params ? `/chat/${params.chatId}` : '/')
}));
vi.mock('$app/state', () => ({ page }));

import { openChat, goToList } from '../lib/utils/navigation';

describe('navigation', () => {
	let mobile: boolean;

	beforeEach(() => {
		mobile = true;
		vi.stubGlobal('matchMedia', () => ({ matches: mobile }));
		goto.mockReset();
		page.params = {};
		page.state = {};
		page.url = new URL('http://localhost/');
	});

	afterEach(() => {
		vi.unstubAllGlobals();
		vi.restoreAllMocks();
	});

	it('keeps the list behind the chat when switching chats on a phone', () => {
		openChat('a');
		expect(goto).toHaveBeenLastCalledWith('/chat/a', { state: { listBehind: true } });

		page.params = { chatId: 'a' };
		page.state = { listBehind: true };
		openChat('b');
		expect(goto).toHaveBeenLastCalledWith('/chat/b', { replaceState: true, state: { listBehind: true } });

		mobile = false;
		page.url = new URL('http://localhost/chat/a');
		openChat('b');
		expect(goto).toHaveBeenLastCalledWith('/chat/b', { state: { listBehind: false } });
	});

	it('steps back only once however often it is asked', () => {
		const back = vi.spyOn(history, 'back').mockImplementation(() => {});
		page.state = { listBehind: true };

		goToList();
		goToList();
		expect(back).toHaveBeenCalledTimes(1);
		window.dispatchEvent(new PopStateEvent('popstate'));
		goToList();
		expect(back).toHaveBeenCalledTimes(2);
		window.dispatchEvent(new PopStateEvent('popstate'));
		expect(goto).not.toHaveBeenCalled();
	});
});
