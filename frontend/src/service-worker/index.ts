// Lets the installed web app open without a connection, and shows notifications while it is closed.
// Only the app's own files are cached: API responses (messages, images) live on other origins and
// are never touched.
import { version } from '$app/env';
import { assets, immutable } from '$app/manifest';
import { self } from '$app/service-worker';

const CACHE = `chat-${version}`;
const SHELL = new URL('/', self.location.origin).href;

const url = (path: string) => new URL(path, self.location.href).href;
const staticFiles = new Set(assets.map((file) => url(file.path)));
// Code and styles are needed to start; emotes and other media are cached when first shown.
const precache = [
	SHELL,
	...staticFiles,
	...immutable.map((file) => url(file.path)).filter((href) => /\.(js|css)$/.test(href))
];

self.addEventListener('install', (event) => {
	event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(precache)));
});

// A new version takes over once every window of the old one is closed, then drops its cache.
self.addEventListener('activate', (event) => {
	event.waitUntil(
		caches.keys().then((keys) =>
			Promise.all(keys.filter((key) => key.startsWith('chat-') && key !== CACHE).map((key) => caches.delete(key)))
		)
	);
});

self.addEventListener('fetch', (event) => {
	const { request } = event;
	const target = new URL(request.url);
	if (request.method !== 'GET' || target.origin !== self.location.origin) return;

	if (target.pathname.startsWith('/_app/immutable/')) {
		event.respondWith(cacheFirst(request));
	} else if (request.mode === 'navigate') {
		// Every route is served by the same page, so one copy covers them all.
		event.respondWith(networkFirst(request, SHELL));
	} else if (staticFiles.has(request.url.split('?')[0])) {
		event.respondWith(networkFirst(request, request.url.split('?')[0]));
	}
});

self.addEventListener('push', (event) => {
	event.waitUntil(showPush(event.data?.json()));
});

async function showPush(message?: { chatId: string; title: string; body: string }) {
	if (!message) return;

	// Apple drops subscriptions whose pushes show nothing. Elsewhere, stay quiet while the app is in use.
	const subscription = await self.registration.pushManager.getSubscription();
	if (!subscription?.endpoint.includes('.push.apple.com/')) {
		const windows = await self.clients.matchAll({ type: 'window' });
		if (windows.some((client) => client.focused)) return;
	}

	await self.registration.showNotification(message.title, {
		body: message.body,
		icon: '/icons/icon-192.png',
		tag: `chat-${message.chatId}`,
		data: { chatId: message.chatId }
	});
}

self.addEventListener('notificationclick', (event) => {
	event.notification.close();
	event.waitUntil(openChat(event.notification.data?.chatId));
});

async function openChat(chatId?: string) {
	const [client] = await self.clients.matchAll({ type: 'window' });
	if (!client) {
		await self.clients.openWindow(chatId ? `/chat/${encodeURIComponent(chatId)}` : '/');
		return;
	}
	// The page navigates itself, which keeps its state.
	client.postMessage({ type: 'open-chat', chatId });
	await client.focus();
}

// Content-hashed files never change.
async function cacheFirst(request: Request): Promise<Response> {
	const cache = await caches.open(CACHE);
	const cached = await cache.match(request);
	if (cached) return cached;

	const response = await fetch(request);
	if (response.ok) await cache.put(request, response.clone()).catch(() => {});
	return response;
}

// These keep their names across deploys, so the server's copy wins while it can be reached.
async function networkFirst(request: Request, key: string): Promise<Response> {
	const cache = await caches.open(CACHE);
	try {
		const response = await fetch(request);
		if (response.ok) await cache.put(key, response.clone()).catch(() => {});
		return response;
	} catch (error) {
		const cached = await cache.match(key);
		if (cached) return cached;
		throw error;
	}
}
