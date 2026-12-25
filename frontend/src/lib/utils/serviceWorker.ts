import { dev } from '$app/env';

/** Web only: the desktop app (app://) ships its files itself, and development should never be cached. */
export function registerServiceWorker(): void {
	if (dev || !('serviceWorker' in navigator) || !/^https?:$/.test(location.protocol)) return;

	navigator.serviceWorker.register('/service-worker.js').catch((error) => {
		console.warn('Service worker registration failed:', error);
	});
}
