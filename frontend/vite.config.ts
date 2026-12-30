import { sveltekit } from '@sveltejs/kit/vite';
import adapter from '@sveltejs/adapter-static';
import { vitePreprocess } from '@sveltejs/vite-plugin-svelte';
import { svelteTesting } from '@testing-library/svelte/vite';
import { defineConfig } from 'vitest/config';
import { loadEnv, type Plugin } from 'vite';
import { execSync } from 'child_process';
import { contentSecurityPolicy } from './csp';

function getAppVersion(): string {
	if (process.env.APP_VERSION) {
		return process.env.APP_VERSION;
	}

	try {
		return execSync('git rev-parse --short HEAD', { encoding: 'utf8' }).trim();
	} catch (error) {
		console.warn('Could not get git commit ID:', error);
		return 'unknown';
	}
}

// SvelteKit has the service worker import the server URLs, which only module workers can, and not
// every browser has those. Ours doesn't use the URLs, so the import is left out.
function classicServiceWorker(): Plugin {
	return {
		name: 'classic-service-worker',
		applyToEnvironment: (environment) => environment.name === 'serviceWorker',
		transform: (code) => code.replace(/^\s*import \{ env \} from '[^']*\/env\.js';/m, 'const env = {};'),
		generateBundle(_, bundle) {
			for (const file of Object.values(bundle)) {
				if (file.type === 'chunk' && file.imports.length > 0) {
					this.error(`The service worker can't import ${file.imports.join(', ')}`);
				}
			}
		}
	};
}

export default defineConfig(({ mode }) => ({
	plugins: [
		sveltekit({
			preprocess: vitePreprocess(),

			compilerOptions: {
				warningFilter: (warning) => {
					if (warning.code === 'a11y_click_events_have_key_events') return false;
					if (warning.code === 'a11y_no_static_element_interactions') return false;
					return true;
				}
			},

			// How often an open page looks for a newer deploy
			version: { pollInterval: 5 * 60 * 1000 },

			// Registered by the root layout, which leaves out the desktop app
			serviceWorker: { register: false },

			// SvelteKit 3 removed the built-in $lib alias
			alias: { $lib: 'src/lib' },

			// Allows the servers this build is configured for (.env or the environment), if any
			csp: contentSecurityPolicy(loadEnv(mode, process.cwd(), 'PUBLIC_'), mode === 'development'),

			// Use static adapter for nginx deployment
			adapter: adapter({
				pages: 'build',
				assets: 'build',
				fallback: 'index.html',
				precompress: false,
				strict: true
			})
		}),
		classicServiceWorker(),
		svelteTesting()
	],
	define: {
		__APP_VERSION__: JSON.stringify(getAppVersion()),
		global: 'globalThis'
	},
	test: {
		environment: 'jsdom',
		setupFiles: ['./src/tests/setup.ts'],
		globals: true
	}
}));
