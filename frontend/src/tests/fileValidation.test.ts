import { describe, expect, it } from 'vitest';
import { validateImageFile } from '$lib/utils/fileValidation';

const MB = 1024 * 1024;
const photo = (size: number) => new File([new Uint8Array(size)], 'a.jpg', { type: 'image/jpeg' });

describe('validateImageFile', () => {
	it('accepts images up to 5 MB', () => {
		expect(validateImageFile(photo(5 * MB)).isValid).toBe(true);
		expect(validateImageFile(photo(5 * MB + 1)).error?.message).toContain('Maximum size is 5MB');
	});

	it('can be given a lower limit', () => {
		expect(validateImageFile(photo(MB), MB).isValid).toBe(true);
		expect(validateImageFile(photo(MB + 1), MB).error?.type).toBe('too_large');
	});
});
