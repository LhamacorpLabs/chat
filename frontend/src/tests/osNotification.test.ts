import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import {
	requestNotificationPermission,
	showMessageNotification,
	cleanupAllNotifications
} from '$lib/utils/osNotification';
import { pushOn } from '$lib/stores/push';

vi.mock('$app/env/public', () => ({ PUBLIC_CHAT_API_URL: '' }));

class MockNotification {
	static permission: NotificationPermission = 'granted';
	static requestPermission = vi.fn(() => Promise.resolve(MockNotification.permission));

	title: string;
	body: string;
	onclick: ((ev: Event) => void) | null = null;
	onclose: (() => void) | null = null;
	onerror: ((ev: Event) => void) | null = null;
	close = vi.fn();

	constructor(title: string, options?: NotificationOptions) {
		this.title = title;
		this.body = options?.body || '';
	}
}

describe('osNotification', () => {
	beforeEach(() => {
		(globalThis as any).Notification = MockNotification;
		MockNotification.permission = 'granted';
		Object.defineProperty(document, 'hidden', { value: true, configurable: true });
	});

	afterEach(() => {
		cleanupAllNotifications();
		vi.restoreAllMocks();
	});

	it('requestNotificationPermission returns granted when already granted', async () => {
		MockNotification.permission = 'granted';
		const result = await requestNotificationPermission();
		expect(result).toBe('granted');
	});

	it('requestNotificationPermission calls requestPermission when default', async () => {
		MockNotification.permission = 'default';
		MockNotification.requestPermission.mockResolvedValueOnce('granted');
		const result = await requestNotificationPermission();
		expect(MockNotification.requestPermission).toHaveBeenCalled();
		expect(result).toBe('granted');
	});

	it('showMessageNotification creates a Notification when the window is hidden', async () => {
		const instances: MockNotification[] = [];
		(globalThis as any).Notification = class extends MockNotification {
			constructor(title: string, options?: NotificationOptions) {
				super(title, options);
				instances.push(this);
			}

			static permission = 'granted' as NotificationPermission;
			static requestPermission = MockNotification.requestPermission;
		};

		await showMessageNotification({
			title: 'New message',
			body: 'Hello!',
			chatId: '123'
		});

		expect(instances.length).toBe(1);
		expect(instances[0].title).toBe('New message');
		expect(instances[0].body).toBe('Hello!');
	});

	it('showMessageNotification does nothing when window is focused', async () => {
		Object.defineProperty(document, 'hidden', { value: false, configurable: true });
		vi.spyOn(document, 'hasFocus').mockReturnValue(true);

		const instances: MockNotification[] = [];
		(globalThis as any).Notification = class extends MockNotification {
			constructor(title: string, options?: NotificationOptions) {
				super(title, options);
				instances.push(this);
			}

			static permission = 'granted' as NotificationPermission;
			static requestPermission = MockNotification.requestPermission;
		};

		await showMessageNotification({
			title: 'Test',
			body: 'Body',
			chatId: '456'
		});

		expect(instances.length).toBe(0);
	});

	it('showMessageNotification does nothing when permission denied', async () => {
		MockNotification.permission = 'denied';

		const instances: MockNotification[] = [];
		(globalThis as any).Notification = class extends MockNotification {
			constructor(title: string, options?: NotificationOptions) {
				super(title, options);
				instances.push(this);
			}

			static permission = 'denied' as NotificationPermission;
			static requestPermission = MockNotification.requestPermission;
		};

		await showMessageNotification({
			title: 'Test',
			body: 'Body',
			chatId: '000'
		});

		expect(instances.length).toBe(0);
	});

	it('leaves the notification up until the user deals with it', async () => {
		vi.useFakeTimers();
		const close = vi.fn();
		(globalThis as any).Notification = class extends MockNotification {
			close = close;
		};

		await showMessageNotification({ title: 'New message', body: 'Hi', chatId: 'c1' });
		vi.advanceTimersByTime(60_000);

		expect(close).not.toHaveBeenCalled();
		vi.useRealTimers();
	});

	it('leaves it to the service worker when push is on', async () => {
		const create = vi.fn();
		(globalThis as any).Notification = class {
			static permission = 'granted';
			constructor() {
				create();
			}
		};
		pushOn.set(true);

		await showMessageNotification({ title: 'New message', body: 'Hi', chatId: 'c1' });

		expect(create).not.toHaveBeenCalled();
		pushOn.set(false);
	});
});
