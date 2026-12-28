import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';

const api = vi.hoisted(() => ({ sendActive: vi.fn(), sendInactive: vi.fn() }));
vi.mock('../lib/api/presence', () => api);

import { startPresence, isAtScreen } from '../lib/services/presence';

describe('presence', () => {
	let focused: boolean;
	let stop: () => void;

	beforeEach(async () => {
		vi.useFakeTimers();
		focused = true;
		vi.spyOn(document, 'hasFocus').mockImplementation(() => focused);
		api.sendActive.mockReset().mockResolvedValue(undefined);
		api.sendInactive.mockReset().mockResolvedValue(undefined);
		stop = startPresence(async () => 'token');
		window.dispatchEvent(new Event('focus'));
		await vi.advanceTimersByTimeAsync(0);
		api.sendActive.mockClear();
	});

	afterEach(() => {
		stop();
		vi.useRealTimers();
		vi.restoreAllMocks();
	});

	it('sends heartbeats while the window is in use and stops once idle', async () => {
		await vi.advanceTimersByTimeAsync(90_000);
		expect(api.sendActive).toHaveBeenCalledTimes(3);
		expect(api.sendInactive).not.toHaveBeenCalled();

		await vi.advanceTimersByTimeAsync(60_000);
		expect(isAtScreen()).toBe(false);
		expect(api.sendActive).toHaveBeenCalledTimes(3);
		expect(api.sendInactive).toHaveBeenCalledTimes(1);

		window.dispatchEvent(new Event('pointermove'));
		await vi.advanceTimersByTimeAsync(0);
		expect(api.sendActive).toHaveBeenCalledTimes(4);
	});

	it('says goodbye as soon as the window loses focus', async () => {
		focused = false;
		window.dispatchEvent(new Event('blur'));
		await vi.advanceTimersByTimeAsync(60_000);

		expect(api.sendInactive).toHaveBeenCalledWith('token', expect.any(String));
		expect(api.sendInactive).toHaveBeenCalledTimes(1);
		expect(api.sendActive).not.toHaveBeenCalled();
		expect(isAtScreen()).toBe(false);
	});
});
