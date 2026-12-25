<script lang="ts">
	import '$lib/styles/tokens.css';
	import { onMount } from 'svelte';
	import { loadAuth } from '$lib/stores/auth';
	import { loadTheme } from '$lib/stores/theme';
	import { checkAndRefreshIfNewDay } from '$lib/utils/dailyRefresh';
	import { startUpdateChecker } from '$lib/utils/updater';
	import { registerServiceWorker } from '$lib/utils/serviceWorker';
	import UpdateBanner from '$lib/components/UpdateBanner.svelte';
	import DebugPanel from '$lib/components/DebugPanel.svelte';

	let { children } = $props();

	onMount(async () => {
		if (checkAndRefreshIfNewDay()) {
			return;
		}

		registerServiceWorker();
		loadTheme();
		await loadAuth();
		startUpdateChecker();
	});
</script>

<svelte:head>
	<title>Chat</title>
	<link rel="icon" href="/logo.png" />
</svelte:head>

<UpdateBanner />
{@render children()}
<DebugPanel />
