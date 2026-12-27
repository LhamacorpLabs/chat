<script lang="ts">
	import { resolve } from '$app/paths';
	import { updated } from '$app/state';
	import { authStore, logout } from '$lib/stores/auth';
	import { chatStore } from '$lib/stores/chat';
	import { chatMuteStore } from '$lib/stores/chatMute';
	import { themeId, setTheme, THEME_OPTIONS, type ThemeId } from '$lib/stores/theme';
	import { pushOn, showPreview, enablePush, disablePush } from '$lib/stores/push';
	import { requestNotificationPermission } from '$lib/utils/osNotification';
	import { checkForUpdate, restartApp, updateReady } from '$lib/utils/updater';
	import Avatar from '$lib/components/Avatar.svelte';
	import AvatarModal from '$lib/components/AvatarModal.svelte';

	const isElectron = !!window.electronAPI;
	const canPush = !isElectron && 'PushManager' in window && 'Notification' in window;

	let permission = $state(globalThis.Notification?.permission);
	let showAvatarModal = $state(false);

	let checking = $state(false);
	let checkResult = $state('');
	const canApplyUpdate = $derived(isElectron ? $updateReady : updated.current);

	async function checkVersion() {
		checking = true;
		checkResult = '';
		try {
			if (isElectron) {
				checkResult = (await checkForUpdate()) ? 'If there is a new version, it downloads in the background' : 'The check failed. Try again.';
			} else {
				checkResult = (await updated.check()) ? '' : 'You have the latest version';
			}
		} catch {
			checkResult = 'The check failed. Try again.';
		}
		checking = false;
	}

	function applyUpdate() {
		if (isElectron) restartApp();
		else location.reload();
	}

	const username = $derived($authStore.user?.username ?? '');
	const mutedChats = $derived($chatStore.chats.filter((chat) => $chatMuteStore.mutedChats[chat.id]));

	async function togglePush() {
		if ($pushOn) return disablePush();
		permission = await requestNotificationPermission();
		const token = $authStore.token;
		if (permission === 'granted' && token) await enablePush(token);
	}
</script>

<div class="settings">
	<div class="content">
		<header>
			<a href={resolve('/(app)')} class="back" aria-label="Back to chats">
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
				<button type="button" class="row" onclick={checkVersion} disabled={checking}>
					<span class="grow">{checking ? 'Checking…' : 'Check for updates'}<span class="hint" role="status">{checkResult}</span></span>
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

	.sign-out {
		border: 1px solid var(--border);
		justify-content: center;
		margin-top: 1.5rem;
		color: var(--danger, #f08a7e);
		font-weight: 600;
		cursor: pointer;
	}
</style>
