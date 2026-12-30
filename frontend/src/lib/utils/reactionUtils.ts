import type { Message, ReactionSummary, ReactionType } from '../types/chat';

/** The message's reactions grouped by type. Names come from the chat's members, by user id. */
export function summarizeReactions(message: Message, memberNames: Record<string, string>): ReactionSummary[] {
	const groups = new Map<ReactionType, ReactionSummary>();
	for (const [userId, type] of Object.entries(message.reactions)) {
		const group = groups.get(type) ?? { type, count: 0, users: [] };
		group.count += 1;
		group.users.push({ userId, username: memberNames[userId] || userId });
		groups.set(type, group);
	}
	return [...groups.values()];
}

/** The user's own reaction, matched by name like everything that is "yours" in this app. */
export function reactionOf(message: Message, memberNames: Record<string, string>, username?: string): ReactionType | null {
	const own = Object.entries(message.reactions).find(([userId]) => memberNames[userId] === username);
	return own?.[1] ?? null;
}
