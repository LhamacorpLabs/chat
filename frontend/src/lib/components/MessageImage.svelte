<script lang="ts">
	import type { LoadedImage } from '../types/chat';

	interface Props {
		image: LoadedImage;
		/** Fill the parent box (grid tile) and crop to cover, instead of natural sizing. */
		fill?: boolean;
		onOpen: () => void;
	}

	let { image, fill = false, onOpen }: Props = $props();
</script>

<div class="message-image-container" class:fill>
	<button class="image-wrapper" class:fill onclick={onOpen} type="button">
		<img src={image.src} alt={image.filename} class="message-image" loading="lazy" />
		<div class="image-overlay"></div>
	</button>
</div>

<style>
	.message-image-container {
		margin: 8px 0;
	}

	.image-wrapper {
		position: relative;
		display: inline-block;
		max-width: 300px;
		border-radius: var(--radius-sm);
		overflow: hidden;
		cursor: pointer;
		box-shadow: var(--shadow-sm);
		transition: transform 0.2s ease;
		border: none;
		padding: 0;
		background: none;
	}

	.image-wrapper:hover {
		transform: scale(1.02);
	}

	.message-image-container.fill {
		margin: 0;
		height: 100%;
	}

	.image-wrapper.fill {
		display: block;
		width: 100%;
		height: 100%;
		max-width: none;
	}

	.image-wrapper.fill:hover {
		transform: none;
	}

	.image-wrapper.fill .message-image {
		height: 100%;
		max-height: none;
	}

	.message-image {
		width: 100%;
		height: auto;
		max-height: 250px;
		object-fit: cover;
		display: block;
	}

	.image-overlay {
		position: absolute;
		top: 0;
		left: 0;
		right: 0;
		bottom: 0;
		background: rgba(0, 0, 0, 0.3);
		display: flex;
		align-items: center;
		justify-content: center;
		opacity: 0;
		transition: opacity 0.2s ease;
	}

	.image-wrapper:hover .image-overlay {
		opacity: 1;
	}

	/* Mobile adjustments */
	@media (max-width: 768px) {
		.image-wrapper:not(.fill) {
			max-width: 250px;
		}

		.image-wrapper:not(.fill) .message-image {
			max-height: 200px;
		}
	}

	@media (max-width: 480px) {
		.image-wrapper:not(.fill) {
			max-width: 200px;
		}

		.image-wrapper:not(.fill) .message-image {
			max-height: 150px;
		}
	}
</style>