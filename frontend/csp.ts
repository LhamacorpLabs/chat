// Content-Security-Policy, emitted by SvelteKit as a <meta> tag so that it also covers the
// desktop app. Directives a meta tag can't carry (frame-ancestors) are set in nginx.conf.

// The servers of this build. The Docker image is built without any: docker-entrypoint.sh adds them.
// Development falls back to the defaults the app itself uses.
function servers(env: Record<string, string | undefined>, development: boolean) {
	return [
		[env.PUBLIC_CHAT_API_URL, 'http://localhost:8080'],
		[env.PUBLIC_AUTH_API_URL, 'https://auth.lhamacorp.com'],
		[env.PUBLIC_MQTT_BROKER_URL, 'ws://localhost:9001']
	]
		.map(([url, fallback]) => url || (development ? fallback : undefined))
		.filter((url) => url !== undefined)
		// The cast satisfies SvelteKit's source type; any scheme and host work at runtime.
		.map((url) => new URL(url).origin as `https://${string}.${string}`);
}

export function contentSecurityPolicy(env: Record<string, string | undefined>, development: boolean) {
	return {
		mode: 'hash' as const,
		directives: {
			'default-src': ['self' as const],
			// SvelteKit adds the hash of its own inline bootstrap script.
			'script-src': ['self' as const],
			// mqtt.js runs its keep-alive timers in a worker created from a blob.
			'worker-src': ['self' as const, 'blob:' as const],
			// Components set style attributes, which hashes can't cover.
			'style-src': ['self' as const, 'unsafe-inline' as const, 'https://fonts.googleapis.com' as const],
			'font-src': ['self' as const, 'data:' as const, 'https://fonts.gstatic.com' as const],
			'img-src': ['self' as const, 'data:' as const, 'blob:' as const],
			'media-src': ['self' as const, 'data:' as const, 'blob:' as const],
			'connect-src': [
				'self' as const,
				// The image viewer fetches data: and blob: URLs to save and share them.
				'data:' as const,
				'blob:' as const,
				...servers(env, development),
				// The download page looks up the latest release.
				'https://api.github.com' as const
			],
			'object-src': ['none' as const],
			'base-uri': ['self' as const],
			'form-action': ['self' as const]
		}
	};
}
