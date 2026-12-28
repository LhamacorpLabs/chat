/**
 * Tells the server while the user is at this window, so it holds back push notifications
 * on their devices: the window is focused and was used recently.
 */

import { sendActive, sendInactive } from '../api/presence';
import { isWindowFocused } from '../utils/notificationSound';

const HEARTBEAT_MS = 30_000;
const IDLE_MS = 2 * 60_000;
const INPUT_EVENTS = ['keydown', 'pointerdown', 'pointermove', 'wheel', 'touchstart'];

const deviceId = Math.random().toString(36).slice(2);
let lastInputAt = Date.now();

export function isAtScreen(): boolean {
	return isWindowFocused() && Date.now() - lastInputAt < IDLE_MS;
}

export function startPresence(getToken: () => Promise<string | null>): () => void {
	let reported = false;
	// One request at a time, so a late heartbeat can't undo a goodbye.
	let queue = Promise.resolve();

	function send(request: (token: string, deviceId: string) => Promise<void>) {
		queue = queue
			.then(async () => {
				const token = await getToken();
				if (token) await request(token, deviceId);
			})
			.catch((error) => console.warn('Could not report presence:', error));
	}

	function arrive() {
		reported = true;
		send(sendActive);
	}

	function leave() {
		if (!reported) return;
		reported = false;
		send(sendInactive);
	}

	function update() {
		if (isAtScreen()) arrive();
		else leave();
	}

	function onInput() {
		lastInputAt = Date.now();
		if (!reported && isWindowFocused()) arrive();
	}

	function onFocus() {
		lastInputAt = Date.now();
		update();
	}

	// Focus moving into an embedded frame also blurs the window, so check once it has settled.
	function onBlur() {
		setTimeout(() => {
			if (!isWindowFocused()) leave();
		});
	}

	function onVisibilityChange() {
		if (document.hidden) leave();
		else onFocus();
	}

	for (const type of INPUT_EVENTS) window.addEventListener(type, onInput, { passive: true });
	window.addEventListener('focus', onFocus);
	window.addEventListener('blur', onBlur);
	window.addEventListener('pagehide', leave);
	document.addEventListener('visibilitychange', onVisibilityChange);
	const heartbeat = setInterval(update, HEARTBEAT_MS);
	update();

	return () => {
		for (const type of INPUT_EVENTS) window.removeEventListener(type, onInput);
		window.removeEventListener('focus', onFocus);
		window.removeEventListener('blur', onBlur);
		window.removeEventListener('pagehide', leave);
		document.removeEventListener('visibilitychange', onVisibilityChange);
		clearInterval(heartbeat);
		leave();
	};
}
