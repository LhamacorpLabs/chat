const KEY = 'recentEmojis';
const MAX = 7;

export function getRecentCodes(): string[] {
	try {
		const parsed = JSON.parse(localStorage.getItem(KEY) ?? '[]');
		return Array.isArray(parsed) ? parsed.filter(c => typeof c === 'string').slice(0, MAX) : [];
	} catch {
		return [];
	}
}

export function recordRecentCode(code: string): void {
	try {
		const next = [code, ...getRecentCodes().filter(c => c !== code)].slice(0, MAX);
		localStorage.setItem(KEY, JSON.stringify(next));
	} catch {
		// storage unavailable (private mode, quota): recents are best-effort
	}
}
