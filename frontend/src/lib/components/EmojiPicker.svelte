<script lang="ts">
	import { onMount } from 'svelte';
	import { emojisByCategory, resolveCode, searchAutocomplete } from '$lib/utils/emojis';
	import type { AutocompleteEntry } from '$lib/utils/emojis';
	import { emotes } from '$lib/utils/emotes';
	import { getRecentCodes } from '$lib/utils/recentEmojis';

	interface Props {
		onSelect: (code: string) => void;
	}

	let { onSelect }: Props = $props();

	let tab = $state<'emoji' | 'emotes'>('emoji');
	let query = $state('');
	let searchInput: HTMLInputElement | undefined = $state();

	const categories = emojisByCategory();
	const recent = getRecentCodes()
		.map(resolveCode)
		.filter((e): e is AutocompleteEntry => !!e);

	let searching = $derived(query.trim().replace(/:/g, '') !== '');
	let results = $derived(searching ? searchAutocomplete(query, 70) : []);

	onMount(() => {
		// Skip autofocus on touch devices so the keyboard doesn't cover the grid.
		if (window.matchMedia('(pointer: fine)').matches) searchInput?.focus();
	});
</script>

{#snippet cell(entry: AutocompleteEntry)}
	<button type="button" class="emoji-item" title={entry.code} onclick={() => onSelect(entry.code)}>
		{#if entry.src}
			<img class="emote-img" src={entry.src} alt={entry.code} loading="lazy" />
		{:else}
			{entry.emoji}
		{/if}
	</button>
{/snippet}

<div class="emoji-picker">
	<div class="picker-header">
		<label class="picker-search">
			<svg aria-hidden="true" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="11" cy="11" r="7" /><path d="M20 20l-4-4" /></svg>
			<span class="sr-only">Search emoji and emotes by name</span>
			<input bind:this={searchInput} bind:value={query} type="text" placeholder="Search…" autocomplete="off" />
		</label>
		{#if emotes.length > 0}
			<div class="picker-tabs" role="tablist">
				<button type="button" role="tab" class="picker-tab" class:active={!searching && tab === 'emoji'} aria-selected={!searching && tab === 'emoji'} onclick={() => { tab = 'emoji'; query = ''; }}>Emoji</button>
				<button type="button" role="tab" class="picker-tab" class:active={!searching && tab === 'emotes'} aria-selected={!searching && tab === 'emotes'} onclick={() => { tab = 'emotes'; query = ''; }}>Emotes</button>
			</div>
		{/if}
	</div>
	<div class="picker-body">
		{#if searching}
			{#if results.length > 0}
				<div class="emoji-grid">
					{#each results as entry (entry.code)}
						{@render cell(entry)}
					{/each}
				</div>
			{:else}
				<p class="picker-empty">No match for “{query.trim()}”.</p>
			{/if}
		{:else if tab === 'emotes'}
			<div class="emoji-grid">
				{#each emotes as entry (entry.code)}
					{@render cell(entry)}
				{/each}
			</div>
		{:else}
			{#if recent.length > 0}
				<div class="picker-section">
					<div class="picker-section-title">Recent</div>
					<div class="emoji-grid">
						{#each recent as entry (entry.code)}
							{@render cell(entry)}
						{/each}
					</div>
				</div>
			{/if}
			{#each categories as group (group.category)}
				<div class="picker-section">
					<div class="picker-section-title">{group.category}</div>
					<div class="emoji-grid">
						{#each group.entries as entry (entry.code)}
							{@render cell({ code: entry.code, emoji: entry.emoji })}
						{/each}
					</div>
				</div>
			{/each}
		{/if}
	</div>
</div>

<style>
	.emoji-picker {
		position: absolute;
		bottom: calc(100% + 14px);
		right: -2.5rem;
		background: var(--panel-bg);
		border: 1px solid var(--border-hover);
		border-radius: var(--radius-lg);
		box-shadow: var(--shadow-lg);
		padding: 0.5rem;
		z-index: 100;
		width: 272px;
		animation: popIn 0.18s var(--ease-out-expo, ease-out);
		transform-origin: bottom right;
	}

	.emoji-grid {
		display: grid;
		grid-template-columns: repeat(7, minmax(0, 1fr));
		gap: 2px;
	}

	.emoji-item {
		display: flex;
		align-items: center;
		justify-content: center;
		width: 100%;
		height: 34px;
		font-size: 1.25rem;
		border: none;
		background: none;
		border-radius: var(--radius-sm);
		cursor: pointer;
		transition: background-color 0.1s ease, transform 0.1s ease;
	}

	.picker-tabs {
		display: flex;
		gap: 2px;
	}

	.picker-tab {
		height: 30px;
		padding: 0 0.5rem;
		border: none;
		background: none;
		border-radius: var(--radius-sm);
		font-size: 0.75rem;
		font-weight: 600;
		color: var(--text-muted);
		cursor: pointer;
		transition: background-color 0.1s ease, color 0.1s ease;
	}

	.picker-tab:hover {
		background: var(--surface-hover);
	}

	.picker-tab.active {
		background: var(--accent-subtle);
		color: var(--text-primary);
	}

	.picker-body {
		height: 176px;
		overflow-x: hidden;
		overflow-y: auto;
	}

	.emote-img {
		width: 28px;
		height: 28px;
		object-fit: contain;
	}

	.emoji-item:hover {
		background: var(--surface-hover);
		transform: scale(1.15);
	}

	.picker-header {
		display: flex;
		align-items: center;
		gap: 6px;
		margin-bottom: 0.375rem;
		padding-bottom: 0.375rem;
		border-bottom: 1px solid var(--border-hover);
	}

	.picker-search {
		display: flex;
		align-items: center;
		gap: 6px;
		flex: 1;
		min-width: 0;
		height: 30px;
		padding: 0 8px;
		border: 1px solid var(--border-hover);
		border-radius: var(--radius-sm);
		background: var(--input-bg);
		color: var(--text-muted);
	}

	.picker-search:focus-within {
		border-color: var(--border-focus);
	}

	/* Override the global input/input:focus styles (ring, padding, width): the
	   wrapper label draws the border and focus state instead. */
	.picker-search input,
	.picker-search input:hover,
	.picker-search input:focus {
		flex: 1;
		width: auto;
		min-width: 0;
		padding: 0;
		border: none;
		outline: none;
		box-shadow: none;
		background: none;
		color: var(--text-primary);
		font-size: 0.8125rem;
		font-family: inherit;
	}

	.sr-only {
		position: absolute;
		width: 1px;
		height: 1px;
		overflow: hidden;
		clip: rect(0 0 0 0);
	}

	.picker-section {
		margin-bottom: 4px;
	}

	.picker-section-title {
		padding: 2px 4px;
		font-size: 0.625rem;
		font-weight: 700;
		letter-spacing: 0.06em;
		text-transform: uppercase;
		color: var(--text-muted);
	}

	.picker-empty {
		margin: 0;
		padding: 2.5rem 0.75rem;
		text-align: center;
		font-size: 0.8125rem;
		color: var(--text-muted);
	}
</style>
