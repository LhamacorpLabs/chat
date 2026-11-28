export interface ParsedMessageContent {
	replyToId: string | null;
	text: string;
	imageIds: string[];
}

// Message content format: "reply:<id>\n<text>\nimage:<id>\nimage:<id>"
const REPLY_PREFIX = 'reply:';
const IMAGE_PREFIX = 'image:';

export function hasReplyOrImages(content: string): boolean {
	return content.includes(REPLY_PREFIX) || content.includes(IMAGE_PREFIX);
}

export function parseMessageContent(content: string): ParsedMessageContent {
	let replyToId: string | null = null;
	const textLines: string[] = [];
	const imageIds: string[] = [];

	for (const line of (content ?? '').split('\n')) {
		const trimmed = line.trim();
		if (trimmed.startsWith(REPLY_PREFIX) && !replyToId) {
			replyToId = trimmed.slice(REPLY_PREFIX.length).trim() || null;
		} else if (trimmed.startsWith(IMAGE_PREFIX)) {
			const imageId = trimmed.slice(IMAGE_PREFIX.length).trim();
			if (imageId) imageIds.push(imageId);
		} else if (trimmed) {
			textLines.push(trimmed);
		}
	}

	return { replyToId, text: textLines.join('\n'), imageIds };
}

export function formatMessageContent(text: string, imageIds: string[] = [], replyToId?: string): string {
	const parts: string[] = [];
	if (replyToId) parts.push(REPLY_PREFIX + replyToId);
	if (text.trim()) parts.push(text);
	for (const imageId of imageIds) parts.push(IMAGE_PREFIX + imageId);
	return parts.join('\n');
}
