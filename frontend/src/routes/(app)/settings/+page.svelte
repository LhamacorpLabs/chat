<script lang="ts">
	import { afterNavigate, goto } from '$app/navigation';
	import { resolve } from '$app/paths';
	import { updated } from '$app/state';
	import { authStore, logout } from '$lib/stores/auth';
	import { chatStore } from '$lib/stores/chat';
	import { chatMuteStore } from '$lib/stores/chatMute';
	import { themeId, setTheme, THEME_OPTIONS, type ThemeId } from '$lib/stores/theme';
	import { pushOn, showPreview, enablePush, disablePush } from '$lib/stores/push';
	import { requestNotificationPermission } from '$lib/utils/osNotification';
	import { checkForUpdate, downloadProgress, restartApp, updateReady } from '$lib/utils/updater';
	import Avatar from '$lib/components/Avatar.svelte';
	import AvatarModal from '$lib/components/AvatarModal.svelte';

	const isElectron = !!window.electronAPI;
	const canPush = !isElectron && 'PushManager' in window && 'Notification' in window;

	let permission = $state(globalThis.Notification?.permission);
	let showAvatarModal = $state(false);

	let checking = $state(false);
	let upToDate = $state(false);
	let checkFailed = $state(false);
	const canApplyUpdate = $derived(isElectron ? $updateReady : updated.current);

	const percent = $derived(typeof $downloadProgress === 'number' ? $downloadProgress : null);
	const downloading = $derived(percent !== null);
	const updateError = $derived(
		$downloadProgress === 'failed' ? 'The download failed. Try again.' : checkFailed ? 'The check failed. Try again.' : ''
	);

	async function checkVersion() {
		checking = true;
		upToDate = false;
		checkFailed = false;
		try {
			if (isElectron) {
				const ok = await checkForUpdate();
				checkFailed = !ok;
				upToDate = ok;
			} else {
				upToDate = !(await updated.check());
			}
		} catch {
			checkFailed = true;
		}
		checking = false;
	}

	function applyUpdate() {
		if (isElectron) restartApp();
		else location.reload();
	}

	const username = $derived($authStore.user?.username ?? '');
	const mutedChats = $derived($chatStore.chats.filter((chat) => $chatMuteStore.mutedChats[chat.id]));

	// Where closing returns to: the page this one was opened from, if it was opened from the app.
	let openedFromApp = false;
	afterNavigate(({ from }) => {
		openedFromApp = !!from;
	});

	function closeOnEscape(event: KeyboardEvent) {
		// An open dialog takes the key for itself.
		if (event.key !== 'Escape' || event.defaultPrevented || showAvatarModal) return;
		close();
	}

	function close() {
		if (openedFromApp) history.back();
		else goto(resolve('/(app)'), { replaceState: true });
	}

	async function togglePush() {
		if ($pushOn) return disablePush();
		permission = await requestNotificationPermission();
		const token = $authStore.token;
		if (permission === 'granted' && token) await enablePush(token);
	}
</script>

<svelte:window onkeydown={closeOnEscape} />

<div class="settings">
	<div class="content">
		<header>
			<a href={resolve('/(app)')} class="back" aria-label="Back to chats" onclick={(e) => { e.preventDefault(); close(); }}>
				<svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M15 6l-6 6 6 6" /></svg>
			</a>
			<h1>Settings</h1>
		</header>

		<section class="group">
			<div class="row">
				<div class="avatar"><Avatar userId={$authStore.user?.id} name={username || '?'} /></div>
				<div>
					<div class="name">{username}</div>
					<div class="hint">{$authStore.user?.email}</div>
				</div>
			</div>
			<button type="button" class="row" onclick={() => (showAvatarModal = true)}>Change profile picture</button>
		</section>

		<h2>Notifications</h2>
		<section class="group">
			{#if canPush}
				<label class="row">
					<span class="grow">
						Push notifications
						<span class="hint">{permission === 'denied' ? 'Blocked in your device settings' : 'While the app is closed'}</span>
					</span>
					<input type="checkbox" role="switch" checked={$pushOn} disabled={permission === 'denied'} onclick={(e) => { e.preventDefault(); togglePush(); }} />
				</label>
				<label class="row">
					<span class="grow">
						Show message text
						<span class="hint">Off shows only who wrote</span>
					</span>
					<input type="checkbox" role="switch" bind:checked={$showPreview} />
				</label>
			{/if}
			{#each mutedChats as chat (chat.id)}
				<div class="row">
					<span class="grow">{chat.name}<span class="hint">Muted</span></span>
					<button type="button" class="btn btn-ghost" onclick={() => chatMuteStore.unmuteChat(chat.id)}>Unmute</button>
				</div>
			{:else}
				<div class="row"><span class="grow">Muted chats</span><span class="hint">None</span></div>
			{/each}
		</section>

		<h2>Appearance</h2>
		<section class="group">
			<label class="row">
				<span class="grow">Theme</span>
				<select value={$themeId} onchange={(e) => setTheme(e.currentTarget.value as ThemeId)}>
					{#each THEME_OPTIONS as option (option.id)}
						<option value={option.id}>{option.label}</option>
					{/each}
				</select>
			</label>
		</section>

		<h2>About</h2>
		<section class="group">
			{#if !isElectron}
				<a href={resolve('/download')} class="row">Get the desktop app</a>
			{/if}
			<div class="row"><span class="grow">Version</span><span class="hint">{__APP_VERSION__}</span></div>
			{#if canApplyUpdate}
				<button type="button" class="row" onclick={applyUpdate}>
					<span class="grow">{isElectron ? 'Restart to update' : 'Reload to update'}<span class="hint">A new version is ready</span></span>
				</button>
			{:else}
				<button type="button" class="row update-row" onclick={checkVersion} disabled={checking || downloading}>
					<span class="grow">
						{downloading ? 'Downloading update' : 'Check for updates'}
						<span class="hint" role="status">{updateError}</span>
						{#if upToDate && !downloading && !updateError}<span class="sr-only" role="status">You have the latest version</span>{/if}
					</span>
					{#if percent}
						<span class="hint">{percent}%</span>
						<span class="bar" style:width="{percent}%" role="progressbar" aria-label="Update download" aria-valuenow={percent}></span>
					{:else if checking || downloading}
						<span class="bar sweep"></span>
					{:else if upToDate && !updateError}
						<svg class="tick" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" width="22" height="22" aria-hidden="true">
							<path pathLength="1" d="M5 12.5l4.5 4.5L19 7.5" />
						</svg>
					{/if}
				</button>
			{/if}
		</section>

		<button type="button" class="group row sign-out" onclick={() => logout()}>Sign out</button>
	</div>
</div>

{#if showAvatarModal}
	<AvatarModal onClose={() => (showAvatarModal = false)} />
{/if}

<style>
	.settings {
		flex: 1;
		width: 100%;
		overflow-y: auto;
		padding: max(1rem, env(safe-area-inset-top)) 1rem max(1.5rem, env(safe-area-inset-bottom));
	}

	.content {
		max-width: 34rem;
		margin: 0 auto;
	}

	header {
		display: flex;
		align-items: center;
		gap: 0.25rem;
		margin-bottom: 1rem;
	}

	.back {
		display: grid;
		place-items: center;
		width: 44px;
		height: 44px;
		color: var(--text-primary);
	}

	h1 {
		margin: 0;
		font-size: 1.5rem;
	}

	h2 {
		margin: 1.5rem 0.25rem 0.5rem;
		font-size: 0.75rem;
		letter-spacing: 0.08em;
		text-transform: uppercase;
		color: var(--text-muted);
	}

	.group {
		background: var(--surface);
		border: 1px solid var(--border);
		border-radius: 14px;
		overflow: hidden;
	}

	.row {
		display: flex;
		align-items: center;
		gap: 0.75rem;
		width: 100%;
		min-height: 3.5rem;
		padding: 0.5rem 1rem;
		border: 0;
		background: none;
		color: var(--text-primary);
		font: inherit;
		text-align: left;
		text-decoration: none;
	}

	.row + .row {
		border-top: 1px solid var(--border);
	}

	button.row,
	a.row,
	label.row {
		cursor: pointer;
	}

	.grow {
		flex: 1;
	}

	.hint {
		display: block;
		font-size: 0.8125rem;
		color: var(--text-secondary);
	}

	.avatar {
		flex: none;
		display: grid;
		place-items: center;
		width: 3.25rem;
		height: 3.25rem;
		border-radius: 50%;
		font-size: 1.25rem;
		font-weight: 650;
		color: #fff;
		background: linear-gradient(135deg, var(--accent), color-mix(in srgb, var(--accent) 55%, #ff6fa8));
	}

	.name {
		font-weight: 600;
	}

	input[role='switch'] {
		appearance: none;
		flex: none;
		width: 50px;
		height: 30px;
		margin: 0;
		border-radius: 15px;
		background: var(--surface-alt) radial-gradient(circle at 15px 15px, #fff 12px, transparent 12.5px);
		border: 1px solid var(--border-hover);
		cursor: pointer;
	}

	input[role='switch']:checked {
		background: var(--accent) radial-gradient(circle at 33px 14px, #fff 12px, transparent 12.5px);
	}

	input[role='switch']:disabled {
		opacity: 0.5;
	}

	select {
		width: auto;
		height: 2.5rem;
		padding: 0 0.5rem;
		border-radius: 8px;
		border: 1px solid var(--border);
		background: var(--surface-alt);
		color: var(--text-primary);
		font: inherit;
	}

	.update-row {
		position: relative;
		overflow: hidden;
	}

	.bar {
		position: absolute;
		left: 0;
		bottom: 0;
		height: 2px;
		background: var(--accent);
		transition: width 0.3s ease-out;
	}

	.sweep {
		width: 40%;
		background: linear-gradient(90deg, transparent, var(--accent-hover), transparent);
		animation: sweep 1.1s ease-in-out infinite;
	}

	@keyframes sweep {
		from {
			transform: translateX(-100%);
		}
		to {
			transform: translateX(250%);
		}
	}

	.sr-only {
		position: absolute;
		width: 1px;
		height: 1px;
		overflow: hidden;
		clip-path: inset(50%);
	}

	.tick {
		color: var(--success-text);
	}

	.tick path {
		stroke-dasharray: 1;
		animation: draw 0.45s ease-out;
	}

	@keyframes draw {
		from {
			stroke-dashoffset: 1;
		}
	}

	@media (prefers-reduced-motion: reduce) {
		.sweep {
			width: 100%;
			animation: none;
		}

		.tick path {
			animation: none;
		}
	}

	.sign-out {
		border: 1px solid var(--border);
		justify-content: center;
		margin-top: 1.5rem;
		color: var(--danger, #f08a7e);
		font-weight: 600;
		cursor: pointer;
	}
</style>
