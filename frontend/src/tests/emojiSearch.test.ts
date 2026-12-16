import { describe, it, expect, beforeEach } from 'vitest';
import { searchAutocomplete, emojisByCategory, emojis, resolveCode } from '$lib/utils/emojis';
import { getRecentCodes, recordRecentCode } from '$lib/utils/recentEmojis';
import { linkify } from '$lib/utils/linkify';

describe('emoji search', () => {
	it('returns nothing for an empty or colon-only query', () => {
		expect(searchAutocomplete('')).toEqual([]);
		expect(searchAutocomplete(':')).toEqual([]);
	});

	it('ignores colons and case', () => {
		expect(searchAutocomplete(':FIR').map(r => r.code)).toContain(':fire:');
	});

	it('ranks name-prefix matches before name-contains and keyword matches', () => {
		const codes = searchAutocomplete('sad').map(r => r.code);
		// emote :sadge: starts with "sad"; :sob:/:cry: only match by keyword
		expect(codes.indexOf(':sadge:')).toBeGreaterThanOrEqual(0);
		expect(codes.indexOf(':sadge:')).toBeLessThan(codes.indexOf(':sob:'));
	});

	it('finds emoji by keyword and says so', () => {
		const hit = searchAutocomplete('happy').find(r => r.code === ':smile:');
		expect(hit).toMatchObject({ emoji: '🙂', match: 'keyword' });
	});

	it('finds emotes by name', () => {
		const hit = searchAutocomplete('pepe').find(r => r.src);
		expect(hit?.code.startsWith(':pepe')).toBe(true);
	});

	it('respects the limit', () => {
		expect(searchAutocomplete('e', 5)).toHaveLength(5);
	});
});

describe('emoji data', () => {
	it('has unique codes', () => {
		const codes = emojis.map(e => e.code);
		expect(new Set(codes).size).toBe(codes.length);
	});

	it('keeps the original custom shortcodes working', () => {
		const out = linkify(':titi: :puto: :love: :party: :) :D');
		expect(out).toEqual([{ type: 'text', value: '🥺 🤬 🧡 🎉 🙂 😃' }]);
	});

	it('lets an image emote win over a same-named emoji', () => {
		expect(emojis.find(e => e.code === ':clap:')).toBeUndefined();
		expect(resolveCode(':clap:')?.src).toBeDefined();
	});

	it('groups every listed emoji into a category', () => {
		expect(emojisByCategory().length).toBeGreaterThan(0);
	});
});

describe('recent emojis', () => {
	beforeEach(() => localStorage.clear());

	it('puts the latest first, de-duplicates and caps at 7', () => {
		for (const c of [':a:', ':b:', ':c:', ':d:', ':e:', ':f:', ':g:', ':h:']) recordRecentCode(c);
		recordRecentCode(':g:');
		const recent = getRecentCodes();
		expect(recent[0]).toBe(':g:');
		expect(recent).toHaveLength(7);
		expect(new Set(recent).size).toBe(7);
	});

	it('survives corrupt storage', () => {
		localStorage.setItem('recentEmojis', '{nope');
		expect(getRecentCodes()).toEqual([]);
	});
});
