import { writable, get } from 'svelte/store';
import type { ChatMember } from '../types/chat';
import { loadPersisted, savePersisted } from '../utils/localJsonStore.js';

const STORAGE_KEY = 'member_colors';

export interface MemberColors {
	[memberId: string]: string;
}

export interface MemberColorsState {
	[chatId: string]: MemberColors;
}

// Readable on both light and dark backgrounds.
const MEMBER_COLORS = [
	'#E74C3C', '#3498DB', '#27AE60', '#E67E22', '#9B59B6', '#1ABC9C',
	'#E91E63', '#D35400', '#2980B9', '#8BC34A', '#AD1457', '#FF9800',
	'#795548', '#673AB7', '#009688', '#F44336', '#607D8B', '#4CAF50'
];

export const memberColorsStore = writable<MemberColorsState>({});

// A stable color per member id, so it's the same everywhere they appear.
function getColorForMember(memberId: string): string {
	let hash = 0;
	for (let i = 0; i < memberId.length; i++) {
		hash = ((hash << 5) - hash + memberId.charCodeAt(i)) | 0;
	}
	return MEMBER_COLORS[Math.abs(hash) % MEMBER_COLORS.length];
}

function saveChatColors(chatId: string, chatColors: MemberColors) {
	const newState: MemberColorsState = { ...get(memberColorsStore), [chatId]: chatColors };
	memberColorsStore.set(newState);
	savePersisted(STORAGE_KEY, newState);
}

export function loadMemberColors() {
	const colors = loadPersisted<MemberColorsState | null>(STORAGE_KEY, null, () => {
		if (typeof localStorage !== 'undefined') localStorage.removeItem(STORAGE_KEY);
	});
	if (colors) memberColorsStore.set(colors);
}

export function getMemberColor(chatId: string, memberId: string): string {
	const chatColors = get(memberColorsStore)[chatId] ?? {};
	if (chatColors[memberId]) return chatColors[memberId];

	const color = getColorForMember(memberId);
	saveChatColors(chatId, { ...chatColors, [memberId]: color });
	return color;
}

// Colors are only used in chats with more than two people.
export function shouldUseMemberColors(members: ChatMember[]): boolean {
	return members.length > 2;
}

export function assignColorsForChat(chatId: string, members: ChatMember[]): void {
	if (!shouldUseMemberColors(members)) return;

	const chatColors = { ...(get(memberColorsStore)[chatId] ?? {}) };
	const missing = members.filter(member => !chatColors[member.id]);
	if (missing.length === 0) return;

	for (const member of missing) chatColors[member.id] = getColorForMember(member.id);
	saveChatColors(chatId, chatColors);
}

export function addMemberColor(chatId: string, memberId: string): string {
	const chatColors = get(memberColorsStore)[chatId] ?? {};
	if (Object.prototype.hasOwnProperty.call(chatColors, memberId)) return chatColors[memberId];

	// The new member plus those already colored.
	if (Object.keys(chatColors).length + 1 <= 2) return '';

	const color = getColorForMember(memberId);
	saveChatColors(chatId, { ...chatColors, [memberId]: color });
	return color;
}
