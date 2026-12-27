import { describe, it, expect, vi } from 'vitest';
import { readWithProgress } from '../../electron/mac-update/download.cjs';

function response(chunks: string[], length?: number) {
	const headers = new Headers();
	if (length) headers.set('content-length', String(length));
	return { headers, body: chunks.map((c) => Buffer.from(c)) };
}

describe('readWithProgress', () => {
	it('returns the whole body and reports each new percent', async () => {
		const onPercent = vi.fn();
		const body = await readWithProgress(response(['ab', 'cd'], 4), onPercent);
		expect(body.toString()).toBe('abcd');
		expect(onPercent.mock.calls).toEqual([[50], [100]]);
	});

	it('reports nothing without a content length', async () => {
		const onPercent = vi.fn();
		await readWithProgress(response(['ab']), onPercent);
		expect(onPercent).not.toHaveBeenCalled();
	});
});
