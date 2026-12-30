import type { ChangesResponse, Message, PagedMessageResponse } from '$lib/types/chat';

// Beyond this many loaded messages the oldest are dropped; they can be paged back in.
const TRIM_ABOVE = 600;
const TRIM_TO = 500;

export interface ChatSource {
	/** The messages before the one numbered `before`, or the newest ones. */
	page(before?: number): Promise<PagedMessageResponse>;
	/** Everything sent or changed after this number. */
	changes(after: number): Promise<ChangesResponse>;
}

/** What brought new messages: the first load, live delivery, or catching up. */
export type UpdateCause = 'first' | 'live' | 'sync' | 'older';

/**
 * The messages of one open chat. Everything that happens in a chat has a number, and `position` is
 * the one up to which nothing is missing. It only moves on when that is certain, so whatever goes
 * wrong, the next sync picks up from there. Live delivery just makes things arrive sooner.
 */
export class ChatSync {
	messages: Message[] = [];
	hasOlder = false;

	private position: number | null = null;
	private running: Promise<void> | null = null;
	private again = false;
	private disposed = false;

	constructor(
		private readonly source: ChatSource,
		private readonly onUpdate: (added: Message[], cause: UpdateCause) => void
	) {}

	get loaded(): boolean {
		return this.position !== null;
	}

	/** The chat isn't open anymore: ignore whatever is still on its way. */
	dispose() {
		this.disposed = true;
	}

	/** A message as the server published it, or answered a send, delete or reaction. */
	receive(message: Message) {
		if (this.disposed) return;
		this.apply([message], 'live');

		if (this.position === null) return;
		if (message.version === this.position + 1) {
			this.position = message.version;
		} else if (message.version > this.position) {
			this.syncInBackground();
		}
	}

	/** The server says the chat got this far. */
	notice(version: number) {
		if (this.position === null || version > this.position) this.syncInBackground();
	}

	/** Shows a change before the server has confirmed it. */
	preview(message: Message) {
		if (!this.disposed) this.apply([message], 'live');
	}

	/** Fetches what is missing. One at a time; asking again meanwhile makes it look once more. */
	sync(): Promise<void> {
		this.again = true;
		this.running ??= this.run().finally(() => (this.running = null));
		return this.running;
	}

	async loadOlder(): Promise<void> {
		if (!this.hasOlder || this.messages.length === 0) return;
		const before = this.messages[0].n;
		const page = await this.source.page(before);
		// The list was started again, or trimmed, in the meantime: this page wouldn't fit on it.
		if (this.disposed || this.messages[0]?.n !== before) return;

		this.hasOlder = page.hasMore;
		this.messages = merge(this.messages, page.messages);
		this.onUpdate([], 'older');

		// Changes to these messages were ignored while they weren't loaded.
		if (this.position !== null && page.version < this.position) {
			this.position = page.version;
			this.syncInBackground();
		}
	}

	private syncInBackground() {
		this.sync().catch((error) => console.warn('Could not sync the chat, trying again later:', error));
	}

	private async run() {
		while (this.again && !this.disposed) {
			this.again = false;
			if (this.position === null) {
				await this.startOver();
				continue;
			}
			const changes = await this.source.changes(this.position);
			if (this.disposed) return;
			if (changes.tooMany) {
				await this.startOver();
			} else {
				this.position = Math.max(this.position, changes.version);
				this.apply(changes.messages, 'sync');
			}
		}
	}

	private async startOver() {
		const page = await this.source.page();
		if (this.disposed) return;

		const first = this.position === null;
		const known = new Set(this.messages.map((message) => message.id));
		const oldest = page.messages.reduce((min, message) => Math.min(min, message.n), Infinity);
		// Live messages may be newer than this page; anything older would leave a hole.
		this.messages = merge(this.messages.filter((message) => message.n >= oldest || message.n > page.version), page.messages);
		this.hasOlder = page.hasMore;
		this.position = page.version;
		this.onUpdate(this.messages.filter((message) => !known.has(message.id)), first ? 'first' : 'sync');
	}

	private apply(incoming: Message[], cause: UpdateCause) {
		const known = new Set(this.messages.map((message) => message.id));
		// Messages from before the loaded ones come when scrolling up.
		const oldest = this.hasOlder ? (this.messages[0]?.n ?? 0) : 0;
		const relevant = incoming.filter((message) => message.n >= oldest);
		if (relevant.length === 0) return;

		this.messages = merge(this.messages, relevant);
		if (this.messages.length > TRIM_ABOVE) {
			this.messages = this.messages.slice(-TRIM_TO);
			this.hasOlder = true;
		}
		this.onUpdate(relevant.filter((message) => !known.has(message.id)), cause);
	}
}

/** One copy of each message, the newest, in the order of the chat. */
function merge(current: Message[], incoming: Message[]): Message[] {
	const byId = new Map(current.map((message) => [message.id, message]));
	for (const message of incoming) {
		const known = byId.get(message.id);
		if (!known || message.version >= known.version) byId.set(message.id, message);
	}
	return [...byId.values()].sort((a, b) => a.n - b.n);
}
