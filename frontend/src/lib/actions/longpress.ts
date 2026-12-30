const DELAY_MS = 450;
const MOVE_TOLERANCE_PX = 10;

/**
 * Calls `onLongPress` when a finger rests on the element. Touch only: a mouse has the hover toolbar.
 * Moving (scrolling) or lifting earlier cancels, and the release that ends a long press doesn't
 * also click whatever was under the finger. The element has `data-holding` while a press is being
 * timed, so it can show that the press is registering.
 */
export function longpress(node: HTMLElement, onLongPress: (node: HTMLElement) => void) {
	let timer: ReturnType<typeof setTimeout> | undefined;
	let start: { x: number; y: number } | null = null;
	let fired = false;

	function cancel() {
		clearTimeout(timer);
		start = null;
		delete node.dataset.holding;
	}

	function handleStart(event: TouchEvent) {
		cancel();
		fired = false;
		if (event.touches.length !== 1) return;
		const { clientX: x, clientY: y } = event.touches[0];
		start = { x, y };
		node.dataset.holding = '';
		timer = setTimeout(() => {
			fired = true;
			// Gone before the callback, which measures and copies the element.
			delete node.dataset.holding;
			onLongPress(node);
		}, DELAY_MS);
	}

	function handleMove(event: TouchEvent) {
		if (!start) return;
		const { clientX, clientY } = event.touches[0];
		if (Math.hypot(clientX - start.x, clientY - start.y) > MOVE_TOLERANCE_PX) cancel();
	}

	function handleEnd(event: TouchEvent) {
		if (fired && event.cancelable) event.preventDefault();
		cancel();
	}

	// Android opens its own menu on a long press.
	function handleContextMenu(event: Event) {
		if (start || fired) event.preventDefault();
	}

	node.addEventListener('touchstart', handleStart, { passive: true });
	node.addEventListener('touchmove', handleMove, { passive: true });
	node.addEventListener('touchend', handleEnd, { passive: false });
	node.addEventListener('touchcancel', cancel);
	node.addEventListener('contextmenu', handleContextMenu);

	return {
		update(callback: (node: HTMLElement) => void) {
			onLongPress = callback;
		},
		destroy() {
			cancel();
			node.removeEventListener('touchstart', handleStart);
			node.removeEventListener('touchmove', handleMove);
			node.removeEventListener('touchend', handleEnd);
			node.removeEventListener('touchcancel', cancel);
			node.removeEventListener('contextmenu', handleContextMenu);
		}
	};
}
