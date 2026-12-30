<script lang="ts">
	import type { ReactionType } from '$lib/types/chat';

	interface Props {
		/** The pressed bubble, which is shown sharp above the blurred chat. */
		source: HTMLElement;
		isOwn: boolean;
		isFavorite: boolean;
		reactions: { type: ReactionType; emoji: string; label: string }[];
		ownReaction: ReactionType | null;
		onReact: (type: ReactionType) => void;
		onReply: () => void;
		onCopy?: () => void;
		onFavorite: () => void;
		onDelete?: () => void;
		onClose: () => void;
	}

	let { source, isOwn, isFavorite, reactions, ownReaction, onReact, onReply, onCopy, onFavorite, onDelete, onClose }: Props = $props();

	const EDGE_PX = 12;

	// Copies the bubble inside a copy of its row, so the row's styles still apply to it.
	function preview(node: HTMLElement) {
		const row = source.closest('.message-item')!.cloneNode(false) as HTMLElement;
		row.classList.remove('selected', 'highlighted');
		const bubble = source.cloneNode(true) as HTMLElement;
		bubble.style.width = `${source.getBoundingClientRect().width}px`;
		row.append(bubble);
		node.append(row);
	}

	// Keeps the whole stack on screen, as close to where the message was as it fits.
	function place(node: HTMLElement) {
		const rect = source.getBoundingClientRect();
		const screen = window.visualViewport;
		const screenTop = screen?.offsetTop ?? 0;
		const screenHeight = screen?.height ?? window.innerHeight;
		const previewNode = node.querySelector<HTMLElement>('.preview')!;
		previewNode.style.maxHeight = '';
		const others = node.offsetHeight - previewNode.offsetHeight;
		previewNode.style.maxHeight = `${Math.max(48, screenHeight - others - 2 * EDGE_PX)}px`;

		const wanted = rect.top - previewNode.offsetTop;
		const lowest = screenTop + screenHeight - node.offsetHeight - EDGE_PX;
		node.style.top = `${Math.max(screenTop + EDGE_PX, Math.min(wanted, lowest))}px`;
		if (isOwn) node.style.right = `${Math.max(EDGE_PX, window.innerWidth - rect.right)}px`;
		else node.style.left = `${Math.max(EDGE_PX, rect.left)}px`;
	}

	// Placed again when the screen changes size, e.g. as the on-screen keyboard closes.
	function position(node: HTMLElement) {
		const update = () => place(node);
		update();
		node.querySelector<HTMLElement>('button')?.focus({ preventScroll: true });
		window.addEventListener('resize', update);
		window.visualViewport?.addEventListener('resize', update);
		return {
			destroy() {
				window.removeEventListener('resize', update);
				window.visualViewport?.removeEventListener('resize', update);
			}
		};
	}

	// Escape closes the menu only, not also the chat behind it.
	function handleKeydown(event: KeyboardEvent) {
		if (event.key !== 'Escape') return;
		event.preventDefault();
		event.stopPropagation();
		onClose();
	}

	// The action goes first: the props describe the pressed message only while the menu is open.
	function run(action: () => void) {
		action();
		onClose();
	}
</script>

<svelte:window onkeydowncapture={handleKeydown} />

<button class="backdrop" onclick={onClose} aria-label="Close message actions" tabindex="-1"></button>

<div class="stack" class:own={isOwn} use:position role="dialog" aria-modal="true" aria-label="Message actions">
	<div class="reactions">
		{#each reactions as reaction (reaction.type)}
			<button class:active={ownReaction === reaction.type} onclick={() => run(() => onReact(reaction.type))} aria-label={reaction.label}>
				{reaction.emoji}
			</button>
		{/each}
	</div>

	<div class="preview" use:preview inert></div>

	<div class="menu" role="menu">
		<button role="menuitem" onclick={() => run(onReply)}>Reply</button>
		{#if onCopy}
			<button role="menuitem" onclick={() => run(onCopy)}>Copy text</button>
		{/if}
		<button role="menuitem" onclick={() => run(onFavorite)}>{isFavorite ? 'Remove from favorites' : 'Add to favorites'}</button>
		{#if onDelete}
			<button role="menuitem" class="danger" onclick={() => run(onDelete)}>Delete message</button>
		{/if}
	</div>
</div>

<style>
	.backdrop {
		position: fixed;
		inset: 0;
		z-index: 9998;
		border: none;
		padding: 0;
		background: var(--overlay-bg);
		-webkit-backdrop-filter: blur(8px);
		backdrop-filter: blur(8px);
	}

	.stack {
		position: fixed;
		z-index: 9999;
		display: flex;
		flex-direction: column;
		align-items: flex-start;
		gap: 8px;
		max-width: calc(100vw - 24px);
		-webkit-user-select: none;
		user-select: none;
		-webkit-touch-callout: none;
	}

	.stack.own {
		align-items: flex-end;
	}

	/* The bubble springs back up as the reactions and menu grow out of it. */
	.preview {
		animation: lift 0.34s cubic-bezier(0.3, 1.6, 0.5, 1) both;
	}

	.reactions {
		transform-origin: 0 100%;
		animation: grow 0.3s cubic-bezier(0.3, 1.5, 0.5, 1) both;
	}

	.menu {
		transform-origin: 0 0;
		animation: grow 0.3s cubic-bezier(0.3, 1.5, 0.5, 1) 0.04s both;
	}

	.own .reactions {
		transform-origin: 100% 100%;
	}

	.own .menu {
		transform-origin: 100% 0;
	}

	.backdrop {
		animation: fade 0.2s ease-out;
	}

	@keyframes lift {
		from {
			transform: scale(0.94);
		}
	}

	@keyframes grow {
		from {
			opacity: 0;
			transform: scale(0.4);
		}
	}

	@keyframes fade {
		from {
			opacity: 0;
		}
	}

	@media (prefers-reduced-motion: reduce) {
		.backdrop,
		.preview,
		.reactions,
		.menu {
			animation: none;
		}
	}

	.preview {
		overflow: hidden;
	}

	/* The copied row only carries the styles: no spacing of its own. */
	.preview > :global(.message-item) {
		margin: 0;
		display: block;
	}

	.reactions,
	.menu {
		flex-shrink: 0;
		background: var(--panel-bg);
		border: 1px solid var(--border-hover);
		box-shadow: var(--shadow-lg);
	}

	.reactions {
		display: flex;
		gap: 4px;
		padding: 4px;
		border-radius: var(--radius-pill);
	}

	.reactions button {
		width: 44px;
		height: 44px;
		border: none;
		border-radius: 50%;
		background: transparent;
		font-size: 1.5rem;
	}

	.reactions button.active {
		background: var(--accent-subtle);
	}

	.menu {
		width: 220px;
		border-radius: 14px;
		overflow: hidden;
	}

	.menu button {
		display: block;
		width: 100%;
		height: 44px;
		padding: 0 1rem;
		border: none;
		background: transparent;
		color: var(--text-primary);
		font: inherit;
		font-size: 0.9375rem;
		text-align: left;
	}

	.menu button + button {
		border-top: 1px solid var(--border);
	}

	.menu button:active {
		background: var(--surface-hover);
	}

	.menu button.danger {
		color: var(--danger);
	}
</style>
