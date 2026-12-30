import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, cleanup, fireEvent } from '@testing-library/svelte';

const updated = vi.hoisted(() => ({ current: false, check: vi.fn() }));
vi.mock('$app/state', () => ({ updated }));

import UpdateBanner from '../lib/components/UpdateBanner.svelte';

describe('UpdateBanner on the web', () => {
	afterEach(() => {
		cleanup();
		updated.current = false;
		updated.check.mockReset();
	});

	it('shows nothing while the page is up to date', () => {
		render(UpdateBanner);
		expect(screen.queryByRole('status')).toBeNull();
	});

	it('offers a reload when a newer version is deployed', () => {
		updated.current = true;
		render(UpdateBanner);
		expect(screen.getByRole('button', { name: 'Reload' })).toBeTruthy();
	});

	it('looks for a newer version when the app comes back to the screen', async () => {
		updated.check.mockRejectedValue(new Error('offline'));
		render(UpdateBanner);
		await fireEvent(document, new Event('visibilitychange'));
		expect(updated.check).toHaveBeenCalledOnce();
	});
});
