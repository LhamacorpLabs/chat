import { describe, it, expect, vi, afterEach } from 'vitest';
import { get } from 'svelte/store';

const api = vi.hoisted(() => ({ fetchPushKey: vi.fn(), savePushSubscription: vi.fn() }));
vi.mock('../lib/api/push', () => api);

import { pushOn, syncPush, enablePush, disablePush } from '../lib/stores/push';

describe('push notifications', () => {
	afterEach(() => vi.unstubAllGlobals());

	it('subscribes with the server key and unsubscribes', async () => {
		const subscription = { unsubscribe: vi.fn() };
		const pushManager = {
			getSubscription: vi.fn().mockResolvedValue(null),
			subscribe: vi.fn().mockResolvedValue(subscription)
		};
		const registration = { pushManager };
		vi.stubGlobal('navigator', {
			serviceWorker: { getRegistration: async () => registration, ready: Promise.resolve(registration) }
		});
		vi.stubGlobal('PushManager', class {});
		api.fetchPushKey.mockResolvedValue('AQID');

		await syncPush('token');
		expect(get(pushOn)).toBe(false);

		await enablePush('token');
		expect(pushManager.subscribe).toHaveBeenCalledWith({ userVisibleOnly: true, applicationServerKey: new Uint8Array([1, 2, 3]) });
		expect(api.savePushSubscription).toHaveBeenCalledWith('token', subscription, [], false);
		expect(get(pushOn)).toBe(true);

		pushManager.getSubscription.mockResolvedValue(subscription);
		await disablePush();
		expect(subscription.unsubscribe).toHaveBeenCalled();
		expect(get(pushOn)).toBe(false);
	});
});
