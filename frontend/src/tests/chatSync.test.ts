import { describe, expect, it, vi, beforeEach, afterEach } from 'vitest';
import { ChatSync, type UpdateCause } from '$lib/chatSync';
import type { Message, ReactionType } from '$lib/types/chat';

interface Entry { n: number; id: string }

/** Behaves like the backend: a numbered log, and messages as they are now. */
class FakeServer {
	log: Entry[] = [];
	stored = new Map<string, Message>();
	down = false;
	pageSize = 50;
	maxChanges = 200;
	/** Resolves when the test says so, to have things happen while a request is on its way. */
	hold: Promise<void> | null = null;
	requests: string[] = [];

	get version() {
		return this.log.length;
	}

	private copy(id: string, version: number): Message {
		return { ...this.stored.get(id)!, version };
	}

	send(text: string): Message {
		const n = this.version + 1;
		this.stored.set(text, {
			id: text, chatId: 'c', n, version: n, userId: 'u', username: 'bob', message: text, reactions: {},
			createdAt: new Date(n * 1000).toISOString()
		});
		this.log.push({ n, id: text });
		return this.copy(text, n);
	}

	change(id: string, change: Partial<Message>): Message {
		this.stored.set(id, { ...this.stored.get(id)!, ...change });
		this.log.push({ n: this.version + 1, id });
		return this.copy(id, this.version);
	}

	react = (id: string, type: ReactionType = 'LIKE') => this.change(id, { reactions: { u2: type } });

	private async answer<T>(request: string, read: () => T): Promise<T> {
		this.requests.push(request);
		if (this.down) throw new Error('down');
		const result = read();
		if (this.hold) await this.hold;
		return result;
	}

	page = (before = Infinity) => this.answer(`page ${before}`, () => {
		const older = [...this.stored.values()].filter((m) => m.n < before).sort((a, b) => b.n - a.n);
		return {
			messages: older.slice(0, this.pageSize).map((m) => this.copy(m.id, this.version)),
			version: this.version,
			hasMore: older.length > this.pageSize
		};
	});

	changes = (after: number) => this.answer(`changes ${after}`, () => {
		const entries = this.log.filter((entry) => entry.n > after);
		if (entries.length > this.maxChanges) return { messages: [], version: this.version, tooMany: true };
		return {
			messages: [...new Set(entries.map((entry) => entry.id))].map((id) => this.copy(id, this.version)).reverse(),
			version: this.version,
			tooMany: false
		};
	});
}

let server: FakeServer;
let updates: { added: string[]; cause: UpdateCause }[];
let chat: ChatSync;

function open(source = server) {
	updates = [];
	chat = new ChatSync(source, (added, cause) => updates.push({ added: added.map((m) => m.id), cause }));
	return chat;
}

const shown = () => chat.messages.map((message) => message.id).join(' ');
const settle = () => new Promise((resolve) => setTimeout(resolve, 5));

function holdRequests() {
	let release = () => {};
	server.hold = new Promise((resolve) => (release = resolve));
	return () => {
		server.hold = null;
		release();
		return settle();
	};
}

beforeEach(() => {
	vi.spyOn(console, 'warn').mockImplementation(() => {});
	server = new FakeServer();
	open();
});

afterEach(() => vi.restoreAllMocks());

describe('ChatSync', () => {
	it('loads the newest messages in order', async () => {
		server.send('a');
		server.send('b');
		await chat.sync();

		expect(shown()).toBe('a b');
		expect(updates).toEqual([{ added: ['a', 'b'], cause: 'first' }]);
	});

	it('follows live messages without asking the server again', async () => {
		await chat.sync();
		server.requests = [];
		chat.receive(server.send('a'));
		chat.receive(server.react('a'));
		chat.receive(server.send('b'));
		chat.notice(server.version);
		await settle();

		expect(shown()).toBe('a b');
		expect(chat.messages[0].reactions).toEqual({ u2: 'LIKE' });
		expect(server.requests).toEqual([]);
	});

	it('shows late and repeated messages once and in order', async () => {
		await chat.sync();
		const a = server.send('a');
		const b = server.send('b');
		chat.receive(b);
		chat.receive(a);
		chat.receive(a);
		chat.receive(b);
		await settle();

		expect(shown()).toBe('a b');
		expect(updates.flatMap((update) => update.added).sort()).toEqual(['a', 'b']);
	});

	it('fetches what it missed when a live message skips a number', async () => {
		await chat.sync();
		server.send('lost');
		chat.receive(server.send('b'));
		await settle();

		expect(shown()).toBe('lost b');
	});

	it('fetches what it missed when the server is ahead', async () => {
		server.send('a');
		await chat.sync();
		server.change('a', { message: '[deleted message]' });
		server.send('b');
		chat.notice(server.version);
		await settle();

		expect(shown()).toBe('a b');
		expect(chat.messages[0].message).toBe('[deleted message]');
	});

	it('misses nothing when a sync fails and live messages follow', async () => {
		server.send('a');
		await chat.sync();
		server.send('lost');
		server.down = true;
		await expect(chat.sync()).rejects.toThrow('down');
		chat.receive(server.send('b'));
		chat.receive(server.send('c'));
		await settle();
		expect(shown()).toBe('a b c');

		server.down = false;
		chat.notice(server.version);
		await settle();
		expect(shown()).toBe('a lost b c');
	});

	it('keeps trying to load after the first load failed', async () => {
		server.send('a');
		server.down = true;
		await expect(chat.sync()).rejects.toThrow('down');
		expect(chat.loaded).toBe(false);

		server.down = false;
		chat.notice(server.version);
		await settle();
		expect(shown()).toBe('a');
	});

	it('keeps live messages that arrive during the first load', async () => {
		server.send('a');
		const release = holdRequests();
		const loading = chat.sync();
		chat.receive(server.send('b'));
		await release();
		await loading;
		await settle();

		expect(shown()).toBe('a b');
	});

	it('looks once more when asked during a sync', async () => {
		await chat.sync();
		const release = holdRequests();
		const syncing = chat.sync();
		server.send('a');
		void chat.sync();
		void chat.sync();
		await release();
		await syncing;

		expect(shown()).toBe('a');
		expect(server.requests.filter((request) => request.startsWith('changes'))).toHaveLength(2);
	});

	it('never replaces a message with an older copy', async () => {
		const sent = server.send('a');
		await chat.sync();
		chat.receive(server.react('a'));
		chat.receive(sent);

		expect(chat.messages[0].reactions).toEqual({ u2: 'LIKE' });
	});

	it('starts over when it missed too much', async () => {
		server.pageSize = 3;
		server.maxChanges = 5;
		server.send('old');
		await chat.sync();
		for (let i = 1; i <= 8; i++) server.send(`m${i}`);
		await chat.sync();

		expect(shown()).toBe('m6 m7 m8');
		expect(chat.hasOlder).toBe(true);
	});

	it('pages back through older messages', async () => {
		server.pageSize = 2;
		['a', 'b', 'c', 'd', 'e'].forEach((text) => server.send(text));
		await chat.sync();
		await chat.loadOlder();
		expect(shown()).toBe('b c d e');
		await chat.loadOlder();
		expect(shown()).toBe('a b c d e');
		expect(chat.hasOlder).toBe(false);
	});

	it('leaves out changes to messages that are not loaded yet', async () => {
		server.pageSize = 1;
		server.send('a');
		server.send('b');
		await chat.sync();
		chat.receive(server.react('a'));
		expect(shown()).toBe('b');

		await chat.loadOlder();
		expect(shown()).toBe('a b');
		expect(chat.messages[0].reactions).toEqual({ u2: 'LIKE' });
	});

	it('catches a change to an older message while that is being loaded', async () => {
		server.pageSize = 1;
		server.send('a');
		server.send('b');
		await chat.sync();
		const release = holdRequests();
		const loading = chat.loadOlder();
		chat.receive(server.react('a'));
		await release();
		await loading;
		await settle();

		expect(chat.messages[0].reactions).toEqual({ u2: 'LIKE' });
	});

	it('ignores late answers once the chat is closed', async () => {
		server.send('a');
		const release = holdRequests();
		const loading = chat.sync();
		chat.dispose();
		await release();
		await loading;
		chat.receive(server.send('b'));

		expect(chat.messages).toEqual([]);
		expect(updates).toEqual([]);
	});

	it('drops the oldest messages of a long session, which can be loaded again', async () => {
		await chat.sync();
		for (let i = 0; i < 601; i++) chat.receive(server.send(`m${i}`));
		expect(chat.messages).toHaveLength(500);
		expect(chat.hasOlder).toBe(true);

		await chat.loadOlder();
		expect(chat.messages).toHaveLength(550);
		expect(chat.messages[0].id).toBe('m51');
	});

	it('ends up like the server however unreliable everything is', async () => {
		let seed = 7;
		const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
		await chat.sync();
		const late: Message[] = [];
		for (let i = 0; i < 400; i++) {
			const live = i > 0 && random() < 0.4 ? server.react(`m${Math.floor(random() * i * 0.6)}`) : server.send(`m${i}`);
			if (!server.stored.has(`m${i}`)) server.send(`m${i}`);
			server.down = random() < 0.3;
			const luck = random();
			if (luck < 0.5) chat.receive(live);
			else if (luck < 0.8) late.push(live);
			if (random() < 0.3 && late.length) chat.receive(late.splice(Math.floor(random() * late.length), 1)[0]);
			if (random() < 0.1) chat.notice(server.version);
			if (random() < 0.2) await Promise.resolve();
		}
		server.down = false;
		chat.notice(server.version + 1);
		await settle();

		const truth = [...server.stored.values()].sort((a, b) => a.n - b.n);
		expect(shown()).toBe(truth.slice(-chat.messages.length).map((m) => m.id).join(' '));
		expect(chat.messages.map((m) => m.reactions)).toEqual(truth.slice(-chat.messages.length).map((m) => m.reactions));
	});
});
