import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { get } from 'svelte/store';

const api = vi.hoisted(() => ({
	fetchPushKey: vi.fn(),
	savePushSubscription: vi.fn(),
	deletePushSubscription: vi.fn()
}));
vi.mock('../lib/api/push', () => api);

import { pushStatus, syncPush, enablePush, disablePush } from '../lib/stores/push';

const KEY = 'AQID';

function subscription() {
	return {
		endpoint: 'https://web.push.apple.com/abc',
		options: { applicationServerKey: new Uint8Array([1, 2, 3]).buffer },
		unsubscribe: vi.fn().mockResolvedValue(true)
	};
}

const pushManager = { getSubscription: vi.fn(), subscribe: vi.fn() };
const permission = { permission: 'default', requestPermission: vi.fn() };

describe('push notifications', () => {
	beforeEach(() => {
		vi.clearAllMocks();
		const registration = { pushManager };
		vi.stubGlobal('navigator', {
			serviceWorker: {
				getRegistration: () => Promise.resolve(registration),
				ready: Promise.resolve(registration)
			}
		});
		vi.stubGlobal('PushManager', class {});
		vi.stubGlobal('Notification', permission);
		api.fetchPushKey.mockResolvedValue(KEY);
		pushStatus.set('unavailable');
	});

	afterEach(() => vi.unstubAllGlobals());

	it('stays hidden when the server has no keys', async () => {
		api.fetchPushKey.mockResolvedValue(null);
		await syncPush('token');
		expect(get(pushStatus)).toBe('unavailable');
	});

	it('subscribes when enabled', async () => {
		pushManager.getSubscription.mockResolvedValue(null);
		await syncPush('token');
		expect(get(pushStatus)).toBe('off');

		const created = subscription();
		permission.requestPermission.mockResolvedValue('granted');
		pushManager.subscribe.mockResolvedValue(created);
		await enablePush('token');

		expect(api.savePushSubscription).toHaveBeenCalledWith('token', created, []);
		expect(get(pushStatus)).toBe('on');
	});

	it('does not subscribe when permission is refused', async () => {
		pushManager.getSubscription.mockResolvedValue(null);
		await syncPush('token');

		permission.requestPermission.mockResolvedValue('default');
		await enablePush('token');

		expect(pushManager.subscribe).not.toHaveBeenCalled();
		expect(get(pushStatus)).toBe('off');
	});

	it('unsubscribes this device and tells the server', async () => {
		const existing = subscription();
		pushManager.getSubscription.mockResolvedValue(existing);

		await disablePush('token');

		expect(existing.unsubscribe).toHaveBeenCalled();
		expect(api.deletePushSubscription).toHaveBeenCalledWith('token', existing.endpoint);
	});
});
