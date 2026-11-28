// Keeps localStorage from growing unbounded with data for chats the user is no longer in.

interface LocalStorageStats {
	totalKeys: number;
	estimatedSize: number;
	keysBySize: Array<{ key: string; size: number }>;
}

const ESSENTIAL_KEYS = ['auth_data', 'theme', 'palette'];
const EMERGENCY_THRESHOLD_BYTES = 5 * 1024 * 1024;
const CLEANUP_INTERVAL_MS = 30 * 60 * 1000;

function getStringSize(str: string): number {
	return new Blob([str]).size;
}

export function getLocalStorageStats(): LocalStorageStats {
	const keysBySize: Array<{ key: string; size: number }> = [];
	let totalSize = 0;

	for (let i = 0; i < localStorage.length; i++) {
		const key = localStorage.key(i);
		if (key) {
			const size = getStringSize(key) + getStringSize(localStorage.getItem(key) || '');
			keysBySize.push({ key, size });
			totalSize += size;
		}
	}

	return {
		totalKeys: localStorage.length,
		estimatedSize: totalSize,
		keysBySize: keysBySize.sort((a, b) => b.size - a.size)
	};
}

// Deletes the entries of a chatId-keyed map that aren't in activeChatIds; true if any were.
function pruneChatIds(map: Record<string, unknown> | undefined, activeChatIds: string[]): boolean {
	if (!map) return false;
	let changed = false;
	for (const chatId of Object.keys(map)) {
		if (!activeChatIds.includes(chatId)) {
			delete map[chatId];
			changed = true;
		}
	}
	return changed;
}

// Loads a JSON entry, lets prune() edit it in place, and writes it back if prune() changed it.
function pruneStoredJson(key: string, prune: (data: Record<string, Record<string, unknown> | undefined>) => boolean): void {
	try {
		const raw = localStorage.getItem(key);
		if (!raw) return;
		const data = JSON.parse(raw);
		if (prune(data)) {
			localStorage.setItem(key, JSON.stringify(data));
		}
	} catch (error) {
		console.warn(`Failed to clean up ${key}:`, error);
	}
}

export function cleanupAllChatData(activeChatIds: string[]): void {
	pruneStoredJson('member_colors', data => pruneChatIds(data, activeChatIds));
	pruneStoredJson('chat-notifications', data => {
		const timestampsChanged = pruneChatIds(data.lastKnownTimestamps, activeChatIds);
		const unreadChanged = pruneChatIds(data.hasUnreadMessages, activeChatIds);
		return timestampsChanged || unreadChanged;
	});
	pruneStoredJson('chat-mute-settings', data => pruneChatIds(data.mutedChats, activeChatIds));
}

// Removes the smallest 30% of keys, keeping the session and appearance settings.
export function emergencyCleanup(): void {
	const stats = getLocalStorageStats();
	if (stats.estimatedSize < EMERGENCY_THRESHOLD_BYTES) return;

	console.warn(`localStorage is large (${Math.round(stats.estimatedSize / 1024)}KB), performing emergency cleanup`);

	const removeCount = Math.floor(stats.keysBySize.length * 0.3);
	if (removeCount === 0) return;

	stats.keysBySize
		.filter(item => !ESSENTIAL_KEYS.includes(item.key))
		.slice(-removeCount)
		.forEach(item => localStorage.removeItem(item.key));
}

export function schedulePeriodicCleanup(): void {
	setInterval(() => {
		try {
			emergencyCleanup();
		} catch (error) {
			console.warn('Periodic cleanup failed:', error);
		}
	}, CLEANUP_INTERVAL_MS);
}
