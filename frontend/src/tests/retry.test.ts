import { describe, expect, it, vi } from 'vitest';
import { ApiError, withRetry } from '$lib/utils/retry';
import { newId } from '$lib/utils/uuid';

describe('withRetry', () => {
	it('repeats after network and server errors', async () => {
		const request = vi.fn()
			.mockRejectedValueOnce(new TypeError('Failed to fetch'))
			.mockRejectedValueOnce(new ApiError('nope', 503))
			.mockResolvedValue('ok');

		expect(await withRetry(request, [0, 0])).toBe('ok');
	});

	it('gives up after the last delay', async () => {
		const request = vi.fn().mockRejectedValue(new ApiError('nope', 500));
		await expect(withRetry(request, [0, 0])).rejects.toThrow('nope');
		expect(request).toHaveBeenCalledTimes(3);
	});

	it('does not repeat what the server refused', async () => {
		const request = vi.fn().mockRejectedValue(new ApiError('nope', 403));
		await expect(withRetry(request, [0, 0])).rejects.toThrow('nope');
		expect(request).toHaveBeenCalledTimes(1);
	});
});

describe('newId', () => {
	const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

	it('makes UUIDs, also without crypto.randomUUID', () => {
		expect(newId()).toMatch(UUID);
		vi.stubGlobal('crypto', { getRandomValues: (bytes: Uint8Array) => bytes.map((_, i) => i * 17) });
		expect(newId()).toMatch(UUID);
		vi.unstubAllGlobals();
	});
});
