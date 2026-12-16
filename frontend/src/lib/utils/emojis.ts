import { emotes } from './emotes';

export type EmojiCategory =
	| 'Faces'
	| 'Hands'
	| 'Hearts & symbols'
	| 'Animals & food'
	| 'Activities & objects'
	| 'Signs & weather';

export const EMOJI_CATEGORIES: EmojiCategory[] = [
	'Faces',
	'Hands',
	'Hearts & symbols',
	'Animals & food',
	'Activities & objects',
	'Signs & weather'
];

export interface EmojiEntry {
	code: string;
	emoji: string;
	/** Name shown/searched without colons; set for every entry shown in the picker. */
	name?: string;
	keywords?: string[];
	/** Entries without a category (plain emoticons like `:)`) are replaced in messages but not listed. */
	category?: EmojiCategory;
}

// glyph | name | keywords | category. Entries marked custom keep the shortcodes
// this app already used, so old messages still render the same.
const F: EmojiCategory = 'Faces';
const H: EmojiCategory = 'Hands';
const S: EmojiCategory = 'Hearts & symbols';
const A: EmojiCategory = 'Animals & food';
const O: EmojiCategory = 'Activities & objects';
const W: EmojiCategory = 'Signs & weather';

const DATA: Array<[string, string, string, EmojiCategory]> = [
	// Faces
	['😀', 'grinning', 'happy smile', F],
	['😃', 'smiley', 'happy smile open', F],
	['🙂', 'smile', 'happy slight', F],
	['😊', 'blush', 'happy shy', F],
	['😂', 'joy', 'lol laugh funny haha', F],
	['🤣', 'rofl', 'lmao laugh', F],
	['😍', 'heart_eyes', 'love crush', F],
	['😘', 'kiss', 'love', F],
	['😎', 'cool', 'sunglasses', F],
	['🤔', 'thinking', 'hmm wonder', F],
	['😅', 'sweat_smile', 'nervous relief', F],
	['😭', 'sob', 'cry sad', F],
	['😢', 'cry', 'sad tear', F],
	['😡', 'angry', 'mad rage', F],
	['🥺', 'titi', 'pleading please puppy', F],
	['😴', 'sleeping', 'tired zzz', F],
	['🤯', 'mind_blown', 'shock wow', F],
	['😱', 'scream', 'fear shock', F],
	['🥳', 'party_face', 'celebrate birthday', F],
	['🤡', 'clown', 'joke', F],
	['😈', 'evil', 'devil smirk', F],
	['👹', 'devil', 'ogre monster', F],
	['💀', 'skull', 'dead lol', F],
	['🙄', 'eye_roll', 'annoyed', F],
	['😬', 'grimace', 'awkward', F],
	['🤢', 'sic', 'sick nausea', F],
	['🤬', 'puto', 'swearing angry curse', F],
	['😛', 'tongue', 'playful silly', F],
	['😕', 'confused', 'unsure', F],
	['😟', 'worried', 'sad concerned', F],
	['😲', 'astonished', 'surprised wow', F],
	['😉', 'wink', 'flirt', F],
	['😇', 'innocent', 'angel halo', F],
	['🤗', 'hug', 'hugging', F],
	['🤫', 'shush', 'quiet secret', F],
	['😏', 'smirk', 'sly', F],
	['😤', 'triumph', 'huff proud', F],
	['😳', 'flushed', 'embarrassed', F],
	['🤪', 'zany', 'crazy silly', F],
	['😐', 'neutral', 'meh blank', F],
	// Hands
	['👍', 'okay', 'thumbsup like ok yes', H],
	['👎', 'thumbsdown', 'dislike no', H],
	['👏', 'clap', 'applause bravo', H],
	['🙌', 'raised_hands', 'praise hooray', H],
	['🙏', 'pray', 'please thanks', H],
	['🤝', 'handshake', 'deal', H],
	['💪', 'muscle', 'strong flex', H],
	['👋', 'wave', 'hello bye', H],
	['🤘', 'rock', 'metal', H],
	['✌️', 'peace', 'victory', H],
	['👀', 'eyes', 'look watch', H],
	['🫡', 'salute', 'respect', H],
	['💅', 'gay', 'nails sassy', H],
	['👌', 'ok_hand', 'perfect fine', H],
	['🤞', 'fingers_crossed', 'luck hope', H],
	['🤙', 'call_me', 'shaka hang loose', H],
	['🖕', 'middle_finger', 'rude', H],
	// Hearts & symbols
	['❤️', 'heart', 'love red', S],
	['🧡', 'love', 'orange heart', S],
	['💙', 'blue_heart', 'love', S],
	['💚', 'green_heart', 'love', S],
	['💜', 'purple_heart', 'love', S],
	['🖤', 'black_heart', 'love dark', S],
	['💔', 'broken_heart', 'sad', S],
	['💯', 'hundred', 'perfect score', S],
	['🔥', 'fire', 'hot lit', S],
	['✨', 'sparkles', 'magic shiny', S],
	['⭐', 'star', 'favorite', S],
	['💥', 'boom', 'explosion', S],
	['💢', 'anger', 'mad', S],
	['💤', 'zzz', 'sleep', S],
	['💩', 'poop', 'lol', S],
	// Animals & food
	['🐶', 'dog', 'puppy pet', A],
	['🐱', 'cat', 'kitty pet', A],
	['🦄', 'unicorn', 'magic', A],
	['🐸', 'frog', 'pepe', A],
	['🐵', 'monkey', 'ape', A],
	['🦁', 'lion', 'king', A],
	['🐷', 'pig', 'oink', A],
	['🐔', 'chicken', 'hen', A],
	['🍕', 'pizza', 'food', A],
	['🍔', 'burger', 'food', A],
	['🍟', 'fries', 'food', A],
	['🌮', 'taco', 'food', A],
	['🍺', 'beer', 'drink cheers', A],
	['🍻', 'beers', 'drink cheers', A],
	['☕', 'coffee', 'drink', A],
	['🍷', 'wine', 'drink', A],
	['🍰', 'cake_slice', 'dessert', A],
	['🍎', 'apple', 'fruit', A],
	['🍌', 'banana', 'fruit', A],
	['🍑', 'peach', 'fruit', A],
	// Activities & objects
	['🎉', 'party', 'tada celebrate', O],
	['🎂', 'cake', 'birthday', O],
	['🎁', 'gift', 'present', O],
	['⚽', 'soccer', 'football sport', O],
	['🏀', 'basketball', 'sport', O],
	['🎮', 'game', 'controller play', O],
	['🚀', 'rocket', 'launch fast', O],
	['💻', 'laptop', 'computer work', O],
	['📱', 'phone', 'mobile', O],
	['💡', 'bulb', 'idea', O],
	['🎵', 'music', 'note song', O],
	['🎧', 'headphones', 'music', O],
	['📌', 'pin', 'important', O],
	['💰', 'money', 'cash rich', O],
	['🏆', 'trophy', 'win', O],
	['🔒', 'lock', 'secure private', O],
	['📷', 'camera', 'photo', O],
	// Signs & weather
	['🚨', 'alert', 'siren warning', W],
	['🆘', 'sos', 'help', W],
	['✅', 'check', 'done yes', W],
	['❌', 'cross', 'no wrong', W],
	['⚠️', 'warning', 'careful', W],
	['❓', 'question', 'what', W],
	['❗', 'exclamation', 'important', W],
	['🌚', 'darkmoon', 'moon', W],
	['🌝', 'lightmoon', 'moon', W],
	['🌈', 'rainbow', 'pride', W],
	['☀️', 'sun', 'sunny', W],
	['🌧️', 'rain', 'weather', W],
	['⚡', 'zap', 'lightning fast', W],
	['❄️', 'snowflake', 'cold winter', W]
];

// Plain emoticons: still replaced in messages, never listed in the picker.
const EMOTICONS: Array<[string, string]> = [
	[':)', '🙂'],
	[':P', '😛'],
	[':/', '😕'],
	[':(', '😟'],
	[':O', '😲'],
	[':D', '😃']
];

const emoteCodes = new Set(emotes.map(e => e.code));

// Image emotes win over a standard emoji with the same code (e.g. :clap:).
const listed: EmojiEntry[] = DATA.map(([emoji, name, keywords, category]) => ({
	code: `:${name}:`,
	emoji,
	name,
	keywords: keywords.split(' '),
	category
})).filter(e => !emoteCodes.has(e.code));

export const emojis: EmojiEntry[] = [
	...EMOTICONS.map(([code, emoji]) => ({ code, emoji })),
	...listed
];

export function emojisByCategory(): Array<{ category: EmojiCategory; entries: EmojiEntry[] }> {
	return EMOJI_CATEGORIES.map(category => ({
		category,
		entries: listed.filter(e => e.category === category)
	})).filter(g => g.entries.length > 0);
}

const entriesByCode = new Map<string, EmojiEntry>(listed.map(e => [e.code, e]));
const emotesByCode = new Map(emotes.map(e => [e.code, e]));

/** Looks a `:code:` up as an emoji or emote; undefined if it no longer exists. */
export function resolveCode(code: string): AutocompleteEntry | undefined {
	const emoji = entriesByCode.get(code);
	if (emoji) return { code, emoji: emoji.emoji };
	const emote = emotesByCode.get(code);
	if (emote) return { code, src: emote.src };
	return undefined;
}

export interface AutocompleteEntry {
	code: string;
	emoji?: string;
	src?: string;
	/** Why it matched; only set on search results. */
	match?: 'name' | 'keyword';
}

interface Searchable {
	entry: AutocompleteEntry;
	name: string;
	keywords: string[];
}

const searchable: Searchable[] = [
	...listed.map(e => ({
		entry: { code: e.code, emoji: e.emoji },
		name: e.name!,
		keywords: e.keywords ?? []
	})),
	...emotes.map(e => ({
		entry: { code: e.code, src: e.src },
		name: e.code.slice(1, -1),
		keywords: [] as string[]
	}))
];

/**
 * Ranked search by name: name starts with the query, then name contains it,
 * then a keyword matches. Ties sort alphabetically. Colons in the query are ignored.
 */
export function searchAutocomplete(query: string, limit = 30): AutocompleteEntry[] {
	const q = query.toLowerCase().replace(/:/g, '').trim();
	if (!q) return [];

	const scored: Array<{ rank: number; name: string; entry: AutocompleteEntry }> = [];
	for (const s of searchable) {
		const n = s.name.toLowerCase();
		let rank = 0;
		let match: 'name' | 'keyword' = 'name';
		if (n.startsWith(q)) rank = 1;
		else if (n.includes(q)) rank = 2;
		else if (s.keywords.some(k => k.startsWith(q))) {
			rank = 3;
			match = 'keyword';
		} else if (s.keywords.some(k => k.includes(q))) {
			rank = 4;
			match = 'keyword';
		}
		if (rank) scored.push({ rank, name: n, entry: { ...s.entry, match } });
	}
	scored.sort((a, b) => a.rank - b.rank || a.name.localeCompare(b.name));
	return scored.slice(0, limit).map(s => s.entry);
}
