import { writable } from 'svelte/store';

export const updateReady = writable(false);
/** Percent of the update downloaded so far, 'failed' if it stopped, or null when idle. */
export const downloadProgress = writable<number | 'failed' | null>(null);

const CHECK_INTERVAL = 30 * 60 * 1000;
let intervalId: ReturnType<typeof setInterval> | null = null;

function getElectronAPI() {
	if (typeof window === 'undefined') return undefined;
	return window.electronAPI;
}

/** Resolves to false when the check failed or could not run. */
export async function checkForUpdate(): Promise<boolean> {
	const electronAPI = getElectronAPI();
	if (!electronAPI) return false;

	downloadProgress.update((p) => (p === 'failed' ? null : p));

	try {
		return await electronAPI.updater.check();
	} catch (e) {
		console.error('Update check failed:', e);
		return false;
	}
}

export async function restartApp() {
	const electronAPI = getElectronAPI();
	if (!electronAPI) return;

	try {
		await electronAPI.updater.quitAndInstall();
	} catch (e) {
		console.error('Relaunch failed:', e);
	}
}

export function startUpdateChecker() {
	const electronAPI = getElectronAPI();
	if (!electronAPI) return;

	electronAPI.updater.onReady(() => {
		downloadProgress.set(null);
		updateReady.set(true);
	});
	electronAPI.updater.onProgress((percent) => downloadProgress.set(percent ?? 'failed'));

	checkForUpdate();
	intervalId = setInterval(checkForUpdate, CHECK_INTERVAL);
}

export function stopUpdateChecker() {
	if (intervalId) {
		clearInterval(intervalId);
		intervalId = null;
	}
}
