import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { longpress } from '../lib/actions/longpress';

function touch(node: HTMLElement, type: string, x = 0, y = 0) {
	const event = new Event(type, { cancelable: true });
	Object.assign(event, { touches: [{ clientX: x, clientY: y }] });
	node.dispatchEvent(event);
	return event;
}

describe('longpress', () => {
	beforeEach(() => vi.useFakeTimers());
	afterEach(() => vi.useRealTimers());

	it('marks the element while the press is timed, and unmarks it before calling back', () => {
		const node = document.createElement('div');
		let holdingAtCallback: boolean | undefined;
		const onLongPress = vi.fn(() => (holdingAtCallback = 'holding' in node.dataset));
		longpress(node, onLongPress);

		touch(node, 'touchstart');
		expect('holding' in node.dataset).toBe(true);
		vi.advanceTimersByTime(450);

		expect(onLongPress).toHaveBeenCalledOnce();
		expect(holdingAtCallback).toBe(false);
		// The release doesn't also click.
		expect(touch(node, 'touchend').defaultPrevented).toBe(true);
	});

	it('gives up when the finger moves, as when scrolling', () => {
		const node = document.createElement('div');
		const onLongPress = vi.fn();
		longpress(node, onLongPress);

		touch(node, 'touchstart');
		touch(node, 'touchmove', 0, 40);
		vi.advanceTimersByTime(450);

		expect('holding' in node.dataset).toBe(false);
		expect(onLongPress).not.toHaveBeenCalled();
	});
});
