<script lang="ts" module>
	export interface LightboxItem {
		src: string;
		alt?: string;
		/** Suggested file name for the download button. */
		filename?: string;
	}
</script>

<script lang="ts">
	interface Props {
		items: LightboxItem[];
		/** Index of the item shown first. */
		startIndex?: number;
		onClose: () => void;
	}

	let { items, startIndex = 0, onClose }: Props = $props();

	const MAX_SCALE = 5;
	const DOUBLE_TAP_SCALE = 2.5;
	const TAP_MAX_MS = 300;
	const TAP_SLOP_PX = 10;

	// svelte-ignore state_referenced_locally
	let index = $state(Math.min(Math.max(startIndex, 0), Math.max(items.length - 1, 0)));
	let scale = $state(1);
	let tx = $state(0);
	let ty = $state(0);
	let swipeX = $state(0);
	let swipeY = $state(0);
	/** True while a finger/mouse is down: disables transitions so movement tracks the pointer. */
	let dragging = $state(false);

	let stage: HTMLDivElement | undefined = $state();
	let imageEls: HTMLImageElement[] = $state([]);

	let current = $derived(items[index]);
	let hasMultiple = $derived(items.length > 1);

	type Point = { x: number; y: number };
	type Gesture =
		| { kind: 'pinch'; startDist: number; startScale: number; startTx: number; startTy: number; anchor: Point }
		| { kind: 'pan'; start: Point; startTx: number; startTy: number }
		| { kind: 'swipe'; start: Point; startTime: number; axis: 'x' | 'y' | null };

	// Plain Map on purpose: pointer bookkeeping must not trigger re-renders.
	// eslint-disable-next-line svelte/prefer-svelte-reactivity
	const pointers = new Map<number, Point>();
	let gesture: Gesture | null = null;
	let tap: { start: Point; time: number; onImage: boolean; moved: boolean } | null = null;
	let lastTap: { point: Point; time: number } | null = null;

	function stageCenter(): Point {
		const rect = stage!.getBoundingClientRect();
		return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
	}

	/** Keep a zoomed image from being dragged past its edges. */
	function clampTranslate(s: number, x: number, y: number): Point {
		const img = imageEls[index];
		if (!stage || !img || s <= 1) return { x: 0, y: 0 };
		const rect = stage.getBoundingClientRect();
		const maxX = Math.max(0, (img.offsetWidth * s - rect.width) / 2);
		const maxY = Math.max(0, (img.offsetHeight * s - rect.height) / 2);
		return { x: Math.min(maxX, Math.max(-maxX, x)), y: Math.min(maxY, Math.max(-maxY, y)) };
	}

	/**
	 * Set the zoom so the image point that was under `anchor` (at the current transform)
	 * ends up under `target`.
	 */
	function zoomTo(newScale: number, anchor: Point, target: Point = anchor, fromScale = scale, fromTx = tx, fromTy = ty) {
		const s = Math.min(MAX_SCALE, Math.max(1, newScale));
		const c = stageCenter();
		const px = (anchor.x - c.x - fromTx) / fromScale;
		const py = (anchor.y - c.y - fromTy) / fromScale;
		const t = clampTranslate(s, target.x - c.x - s * px, target.y - c.y - s * py);
		scale = s;
		tx = t.x;
		ty = t.y;
	}

	function resetZoom() {
		scale = 1;
		tx = 0;
		ty = 0;
	}

	function goTo(next: number) {
		if (next < 0 || next >= items.length || next === index) return;
		index = next;
		resetZoom();
	}

	function distance(a: Point, b: Point) {
		return Math.hypot(a.x - b.x, a.y - b.y);
	}

	function midpoint(a: Point, b: Point): Point {
		return { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 };
	}

	function startSingle(point: Point) {
		gesture =
			scale > 1
				? { kind: 'pan', start: point, startTx: tx, startTy: ty }
				: { kind: 'swipe', start: point, startTime: performance.now(), axis: null };
	}

	function startPinch() {
		const [a, b] = [...pointers.values()];
		swipeX = 0;
		swipeY = 0;
		tap = null;
		gesture = {
			kind: 'pinch',
			startDist: distance(a, b) || 1,
			startScale: scale,
			startTx: tx,
			startTy: ty,
			anchor: midpoint(a, b)
		};
	}

	function onPointerDown(event: PointerEvent) {
		if (event.pointerType === 'mouse' && event.button !== 0) return;
		stage?.setPointerCapture(event.pointerId);
		const point = { x: event.clientX, y: event.clientY };
		pointers.set(event.pointerId, point);
		dragging = true;

		if (pointers.size === 1) {
			tap = {
				start: point,
				time: performance.now(),
				onImage: event.target instanceof HTMLImageElement,
				moved: false
			};
			startSingle(point);
		} else if (pointers.size === 2) {
			startPinch();
		}
	}

	function onPointerMove(event: PointerEvent) {
		if (!pointers.has(event.pointerId)) return;
		const point = { x: event.clientX, y: event.clientY };
		pointers.set(event.pointerId, point);

		if (tap && distance(point, tap.start) > TAP_SLOP_PX) tap.moved = true;
		if (!gesture) return;

		if (gesture.kind === 'pinch' && pointers.size >= 2) {
			const [a, b] = [...pointers.values()];
			const ratio = distance(a, b) / gesture.startDist;
			zoomTo(gesture.startScale * ratio, gesture.anchor, midpoint(a, b), gesture.startScale, gesture.startTx, gesture.startTy);
		} else if (gesture.kind === 'pan') {
			const t = clampTranslate(
				scale,
				gesture.startTx + point.x - gesture.start.x,
				gesture.startTy + point.y - gesture.start.y
			);
			tx = t.x;
			ty = t.y;
		} else if (gesture.kind === 'swipe') {
			const dx = point.x - gesture.start.x;
			const dy = point.y - gesture.start.y;
			if (!gesture.axis && Math.max(Math.abs(dx), Math.abs(dy)) > TAP_SLOP_PX) {
				gesture.axis = Math.abs(dx) > Math.abs(dy) ? 'x' : 'y';
			}
			if (gesture.axis === 'x') {
				const atEdge = (dx > 0 && index === 0) || (dx < 0 && index === items.length - 1);
				swipeX = atEdge ? dx * 0.3 : dx;
			} else if (gesture.axis === 'y') {
				swipeY = dy;
			}
		}
	}

	function finishSwipe(g: Extract<Gesture, { kind: 'swipe' }>) {
		const elapsed = Math.max(1, performance.now() - g.startTime);
		const width = stage?.clientWidth ?? window.innerWidth;
		if (g.axis === 'x') {
			const fast = Math.abs(swipeX) / elapsed > 0.5 && Math.abs(swipeX) > 30;
			if (fast || Math.abs(swipeX) > Math.max(60, width * 0.2)) {
				goTo(swipeX < 0 ? index + 1 : index - 1);
			}
		} else if (g.axis === 'y') {
			const fast = Math.abs(swipeY) / elapsed > 0.5 && Math.abs(swipeY) > 40;
			if (fast || Math.abs(swipeY) > 120) {
				onClose();
				return;
			}
		}
		swipeX = 0;
		swipeY = 0;
	}

	function handleTap(point: Point, onImage: boolean) {
		const now = performance.now();
		if (onImage && lastTap && now - lastTap.time < TAP_MAX_MS && distance(point, lastTap.point) < 30) {
			lastTap = null;
			if (scale > 1) resetZoom();
			else zoomTo(DOUBLE_TAP_SCALE, point);
			return;
		}
		if (!onImage) {
			onClose();
			return;
		}
		lastTap = { point, time: now };
	}

	function onPointerUp(event: PointerEvent) {
		if (!pointers.has(event.pointerId)) return;
		pointers.delete(event.pointerId);
		const cancelled = event.type === 'pointercancel';

		if (gesture?.kind === 'swipe') {
			if (cancelled) {
				swipeX = 0;
				swipeY = 0;
			} else {
				finishSwipe(gesture);
			}
		}

		if (!cancelled && tap && !tap.moved && pointers.size === 0 && performance.now() - tap.time < TAP_MAX_MS) {
			handleTap({ x: event.clientX, y: event.clientY }, tap.onImage);
		}

		if (pointers.size === 1) {
			// Lifted one finger of a pinch: keep panning with the other, but never start a swipe.
			const [remaining] = [...pointers.values()];
			gesture = scale > 1 ? { kind: 'pan', start: remaining, startTx: tx, startTy: ty } : null;
		} else if (pointers.size === 0) {
			gesture = null;
			tap = null;
			dragging = false;
			if (scale < 1.02) resetZoom();
		}
	}

	function onWheel(event: WheelEvent) {
		event.preventDefault();
		zoomTo(scale * Math.exp(-event.deltaY * 0.002), { x: event.clientX, y: event.clientY });
	}

	$effect(() => {
		if (!stage) return;
		const el = stage;
		// Registered manually: the listener must be non-passive to stop the page from scrolling.
		el.addEventListener('wheel', onWheel, { passive: false });
		return () => el.removeEventListener('wheel', onWheel);
	});

	function handleKeydown(event: KeyboardEvent) {
		if (event.key === 'Escape') onClose();
		else if (event.key === 'ArrowLeft') goTo(index - 1);
		else if (event.key === 'ArrowRight') goTo(index + 1);
	}

	function extensionFor(blob: Blob, url: string): string {
		const fromType = blob.type.split('/')[1]?.split(';')[0]?.replace('jpeg', 'jpg');
		if (fromType) return fromType;
		const match = url.split(/[?#]/)[0].match(/\.([a-z0-9]{2,5})$/i);
		return match ? match[1] : 'png';
	}

	async function download() {
		const { src, alt, filename } = current;
		try {
			const blob = await (await fetch(src)).blob();
			const objectUrl = URL.createObjectURL(blob);
			const name = filename || `${alt || 'image'}.${extensionFor(blob, src)}`;
			const link = document.createElement('a');
			link.href = objectUrl;
			link.download = name;
			document.body.appendChild(link);
			link.click();
			link.remove();
			setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
		} catch {
			// Cross-origin sources without CORS can't be fetched - fall back to opening them.
			window.open(src, '_blank', 'noopener');
		}
	}

	let backdropOpacity = $derived(0.9 * (1 - Math.min(Math.abs(swipeY) / 400, 0.6)));
</script>

<svelte:window onkeydown={handleKeydown} />

<div
	class="lightbox-overlay"
	role="dialog"
	aria-modal="true"
	aria-label="Image preview"
	style:background="rgba(0, 0, 0, {backdropOpacity})"
>
	<!-- svelte-ignore a11y_no_static_element_interactions -->
	<div
		class="lightbox-stage"
		bind:this={stage}
		onpointerdown={onPointerDown}
		onpointermove={onPointerMove}
		onpointerup={onPointerUp}
		onpointercancel={onPointerUp}
	>
		<div
			class="lightbox-track"
			class:animating={!dragging}
			style:transform="translate3d(calc({-index * 100}% + {swipeX}px), {swipeY}px, 0)"
		>
			{#each items as item, i (i)}
				<div class="lightbox-slide" aria-hidden={i !== index}>
					<img
						bind:this={imageEls[i]}
						src={item.src}
						alt={item.alt ?? ''}
						class="lightbox-content"
						class:animating={!dragging}
						class:zoomed={i === index && scale > 1}
						draggable="false"
						style:transform={i === index ? `translate3d(${tx}px, ${ty}px, 0) scale(${scale})` : undefined}
					/>
				</div>
			{/each}
		</div>
	</div>

	{#if hasMultiple}
		<div class="lightbox-counter" aria-live="polite">{index + 1} / {items.length}</div>
		<button
			class="lightbox-btn lightbox-nav prev"
			type="button"
			onclick={() => goTo(index - 1)}
			disabled={index === 0}
			aria-label="Previous image"
			title="Previous"
		>
			<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
				<path d="m15 6-6 6 6 6" />
			</svg>
		</button>
		<button
			class="lightbox-btn lightbox-nav next"
			type="button"
			onclick={() => goTo(index + 1)}
			disabled={index === items.length - 1}
			aria-label="Next image"
			title="Next"
		>
			<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
				<path d="m9 6 6 6-6 6" />
			</svg>
		</button>
	{/if}

	<div class="lightbox-actions">
		<button class="lightbox-btn" type="button" onclick={download} aria-label="Download image" title="Download">
			<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
				<path d="M12 3v12" />
				<path d="m7 11 5 5 5-5" />
				<path d="M5 21h14" />
			</svg>
		</button>
		<button class="lightbox-btn" type="button" onclick={onClose} aria-label="Close preview" title="Close">
			<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
				<path d="M6 6l12 12" />
				<path d="M18 6 6 18" />
			</svg>
		</button>
	</div>
</div>

<style>
	.lightbox-overlay {
		position: fixed;
		inset: 0;
		z-index: 9999;
		overflow: hidden;
		outline: none;
	}

	.lightbox-stage {
		position: absolute;
		inset: 0;
		/* We handle pinch, pan and swipe ourselves. */
		touch-action: none;
		user-select: none;
		-webkit-user-select: none;
	}

	.lightbox-track {
		display: flex;
		width: 100%;
		height: 100%;
		will-change: transform;
	}

	.lightbox-track.animating,
	.lightbox-content.animating {
		transition: transform 0.25s var(--ease-standard, ease);
	}

	.lightbox-slide {
		flex: 0 0 100%;
		height: 100%;
		display: flex;
		align-items: center;
		justify-content: center;
		overflow: hidden;
	}

	.lightbox-content {
		max-width: 95vw;
		max-height: 95vh;
		max-height: 95dvh;
		object-fit: contain;
		border-radius: var(--radius-md);
		display: block;
		transform-origin: center center;
		-webkit-user-drag: none;
		cursor: zoom-in;
	}

	.lightbox-content.zoomed {
		cursor: grab;
		border-radius: 0;
	}

	.lightbox-actions {
		position: absolute;
		top: calc(8px + env(safe-area-inset-top, 0px));
		right: calc(8px + env(safe-area-inset-right, 0px));
		display: flex;
		gap: 8px;
	}

	.lightbox-counter {
		position: absolute;
		top: calc(14px + env(safe-area-inset-top, 0px));
		left: calc(14px + env(safe-area-inset-left, 0px));
		padding: 4px 10px;
		border-radius: 999px;
		background: rgba(0, 0, 0, 0.6);
		color: white;
		font-size: 13px;
		pointer-events: none;
	}

	.lightbox-btn {
		display: flex;
		align-items: center;
		justify-content: center;
		width: 36px;
		height: 36px;
		padding: 0;
		border: none;
		border-radius: 50%;
		background: rgba(0, 0, 0, 0.6);
		color: white;
		cursor: pointer;
		opacity: 0.85;
		transition: opacity var(--duration-slower) var(--ease-standard);
	}

	.lightbox-btn:hover,
	.lightbox-btn:focus-visible {
		opacity: 1;
		background: rgba(0, 0, 0, 0.85);
	}

	.lightbox-nav {
		position: absolute;
		top: 50%;
		transform: translateY(-50%);
		width: 44px;
		height: 44px;
	}

	.lightbox-nav.prev {
		left: 12px;
	}

	.lightbox-nav.next {
		right: 12px;
	}

	.lightbox-nav:disabled {
		opacity: 0.25;
		cursor: default;
	}

	/* Touch devices swipe instead. */
	@media (hover: none) {
		.lightbox-nav {
			display: none;
		}
	}
</style>
