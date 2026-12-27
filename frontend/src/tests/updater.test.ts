import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { get } from 'svelte/store';
import {
	updateReady,
	downloadProgress,
	checkForUpdate,
	startUpdateChecker,
	stopUpdateChecker,
	restartApp
} from '$lib/utils/updater';

function mockElectronAPI() {
	const check = vi.fn().mockResolvedValue(true);
	const quitAndInstall = vi.fn().mockResolvedValue(undefined);
	let readyCallback: (() => void) | null = null;

	let progressCallback: ((percent: number | null) => void) | null = null;

	(window as any).electronAPI = {
		isElectron: true,
		updater: {
			check,
			quitAndInstall,
			onReady: vi.fn((cb: () => void) => {
				readyCallback = cb;
			}),
			onProgress: vi.fn((cb: (percent: number | null) => void) => {
				progressCallback = cb;
			})
		}
	};

	return {
		check,
		quitAndInstall,
		fireReady: () => readyCallback?.(),
		fireProgress: (percent: number | null) => progressCallback?.(percent)
	};
}

describe('updater', () => {
	beforeEach(() => {
		updateReady.set(false);
		downloadProgress.set(null);
	});

	afterEach(() => {
		stopUpdateChecker();
		delete (window as any).electronAPI;
		vi.restoreAllMocks();
	});

	it('does nothing when electronAPI is unavailable', async () => {
		delete (window as any).electronAPI;
		expect(() => startUpdateChecker()).not.toThrow();
		await expect(restartApp()).resolves.toBeUndefined();
	});

	it('checks for updates on start and sets updateReady when the main process reports one downloaded', async () => {
		const api = mockElectronAPI();
		startUpdateChecker();

		await vi.waitFor(() => expect(api.check).toHaveBeenCalledTimes(1));
		expect(updateReady).toHaveProperty('subscribe');

		let ready = false;
		const unsubscribe = updateReady.subscribe((v) => (ready = v));
		expect(ready).toBe(false);

		api.fireReady();
		expect(ready).toBe(true);
		unsubscribe();
	});

	it('tracks download progress, a failed download, and clears once ready', async () => {
		const api = mockElectronAPI();
		startUpdateChecker();

		api.fireProgress(42);
		expect(get(downloadProgress)).toBe(42);
		api.fireProgress(null);
		expect(get(downloadProgress)).toBe('failed');
		await checkForUpdate();
		expect(get(downloadProgress)).toBeNull();
		api.fireProgress(100);
		api.fireReady();
		expect(get(downloadProgress)).toBeNull();
	});

	it('passes a failed check on to the caller', async () => {
		const api = mockElectronAPI();
		api.check.mockResolvedValue(false);
		await expect(checkForUpdate()).resolves.toBe(false);
	});

	it('restartApp asks the main process to quit and install the update', async () => {
		const api = mockElectronAPI();
		await restartApp();
		expect(api.quitAndInstall).toHaveBeenCalledTimes(1);
	});
});
