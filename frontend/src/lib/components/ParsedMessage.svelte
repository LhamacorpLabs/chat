<script lang="ts">
	import { parseMessageContent } from '../utils/messageContent';
	import { linkify } from '../utils/linkify';
	import LinkifiedText from './LinkifiedText.svelte';
	import MessageImage from './MessageImage.svelte';
	import ReplyPreview from './ReplyPreview.svelte';
	import LoadingSpinner from './ui/LoadingSpinner.svelte';
	import MediaLightbox from './ui/MediaLightbox.svelte';
	import { getImage } from '../api/chat';
	import { authStore } from '../stores/auth';
	import type { LoadedImage, Message } from '../types/chat';

	interface Props {
		content: string;
		messages?: Message[];
		onReplyClick?: (messageId: string) => void;
		onLinkClick: (url: string) => void;
	}

	let { content, messages = [], onReplyClick, onLinkClick }: Props = $props();

	// Parse message content (derived, no side effects)
	let parsedReply = $derived(parseMessageContent(content));
	let repliedMessage = $derived(
		parsedReply.replyToId ? messages.find((m) => m.id === parsedReply.replyToId) : null
	);
	// Apply linkify to reply text for emoji translation and link processing
	let replyTextSegments = $derived(
		parsedReply.text ? linkify(parsedReply.text) : []
	);
	// Process fallback content as well
	let fallbackSegments = $derived(linkify(content));

	// State for image loading - keyed by content to avoid loops
	let loadState = $state<{
		content: string;
		loadedImages: (LoadedImage | null)[];
		loadingImages: boolean;
		hasLoadedOnce: boolean;
		loadingFailed: boolean;
	}>({
		content: '',
		loadedImages: [],
		loadingImages: false,
		hasLoadedOnce: false,
		loadingFailed: false
	});

	// All of this message's images share one lightbox so they can be swiped through.
	let viewableImages = $derived(
		loadState.loadedImages.filter((image): image is LoadedImage => image !== null)
	);
	let lightboxItems = $derived(
		viewableImages.map((image) => ({
			src: image.src,
			alt: image.filename,
			filename: image.filename
		}))
	);
	let lightboxIndex = $state<number | null>(null);

	function openLightbox(image: LoadedImage) {
		const index = viewableImages.indexOf(image);
		lightboxIndex = index === -1 ? 0 : index;
	}

	// Only trigger effect when content actually changes
	$effect(() => {
		if (loadState.content !== content) {
			// Content changed, reset state and load images
			loadState = {
				content,
				loadedImages: [],
				loadingImages: false,
				hasLoadedOnce: false,
				loadingFailed: false
			};

			// Load images if we have any
			if (parsedReply.imageIds.length > 0) {
				loadImages();
			}
		}
	});

	async function loadImages() {
		if (!$authStore.token || parsedReply.imageIds.length === 0 || loadState.hasLoadedOnce) return;

		loadState.hasLoadedOnce = true;
		loadState.loadingImages = true;
		loadState.loadingFailed = false;

		try {
			const imagePromises = parsedReply.imageIds.map(async (imageId) => {
				try {
					return await getImage($authStore.token!, imageId);
				} catch (error) {
					console.warn('Failed to load image:', imageId, error);
					return null;
				}
			});

			const images = await Promise.all(imagePromises);
			loadState.loadedImages = images;

			// If all images failed to load, mark as failed
			const hasAnyValidImages = images.some(img => img !== null);
			if (!hasAnyValidImages) {
				loadState.loadingFailed = true;
			}

		} catch (error) {
			console.error('Failed to load images:', error);
			loadState.loadedImages = parsedReply.imageIds.map(() => null);
			loadState.loadingFailed = true;
		} finally {
			loadState.loadingImages = false;
		}
	}
</script>

{#if loadState.loadingFailed}
	<!-- Fallback: display processed message when loading failed -->
	<div class="message-text">
		<LinkifiedText segments={fallbackSegments} {onLinkClick} />
	</div>
{:else}
	<!-- Normal parsed message display -->

	<!-- Render reply preview if this is a reply -->
	{#if parsedReply.replyToId}
		<ReplyPreview
			message={repliedMessage ?? null}
			mode="display"
			onClick={() => onReplyClick?.(parsedReply.replyToId!)}
		/>
	{/if}

	<!-- Render text content if any -->
	{#if parsedReply.text}
		<div class="message-text">
			<LinkifiedText segments={replyTextSegments} {onLinkClick} />
		</div>
	{/if}

	<!-- Render images -->
	{#if parsedReply.imageIds.length > 0}
		{@const count = parsedReply.imageIds.length}
		<div class="message-images" class:grid={count > 1} class:odd={count > 2 && count % 2 === 1}>
			{#if loadState.loadingImages}
				{#each parsedReply.imageIds as imageId (imageId)}
					{#if count === 1}
						<div class="image-loading">
							<LoadingSpinner size="sm" label="Loading image..." />
						</div>
					{:else}
						<div class="tile">
							<div class="image-loading">
								<LoadingSpinner size="sm" label="Loading image..." />
							</div>
						</div>
					{/if}
				{/each}
			{:else}
				{#each loadState.loadedImages as image, index (image?.id ?? index)}
					{#if image}
						{#if count === 1}
							<MessageImage {image} onOpen={() => openLightbox(image)} />
						{:else}
							<div class="tile">
								<MessageImage {image} fill onOpen={() => openLightbox(image)} />
							</div>
						{/if}
					{/if}
				{/each}
			{/if}
		</div>
	{/if}

	{#if lightboxIndex !== null && lightboxItems.length > 0}
		<MediaLightbox
			items={lightboxItems}
			startIndex={lightboxIndex}
			onClose={() => (lightboxIndex = null)}
		/>
	{/if}
{/if}

<style>
	/* Inline, so the bubble's time can share the last line. */
	.message-text {
		display: inline;
		white-space: pre-wrap;
		word-wrap: break-word;
		overflow-wrap: break-word;
	}

	.message-images :global(.message-image-container:not(.fill)) {
		margin: 0;
	}

	.message-text + .message-images {
		margin-top: 8px;
	}

	/* Multiple images: 2-column grid of square tiles; with an odd count the
	   first image spans the full row as a wide banner. */
	.message-images.grid {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 4px;
		width: 420px;
		max-width: 100%;
	}

	.tile {
		aspect-ratio: 1 / 1;
		min-width: 0;
		border-radius: var(--radius-sm);
		overflow: hidden;
	}

	.message-images.odd .tile:first-child {
		grid-column: 1 / -1;
		aspect-ratio: 2 / 1;
	}

	.image-loading {
		display: flex;
		flex-direction: column;
		align-items: center;
		padding: 16px;
		background: var(--surface-hover);
		border-radius: var(--radius-sm);
		border: 1px dashed var(--border);
		min-width: 120px;
	}

	.tile .image-loading {
		height: 100%;
		min-width: 0;
		box-sizing: border-box;
		justify-content: center;
	}
</style>