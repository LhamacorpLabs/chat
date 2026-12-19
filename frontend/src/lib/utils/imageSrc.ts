import type { ImageAttachment } from '../types/chat';

/** Build a displayable src (data URL) for an image attachment, or '' when its content isn't loaded. */
export function imageSrc(attachment: ImageAttachment): string {
	const content = attachment.content;
	if (!content) return '';
	if (content.startsWith('data:')) return content;
	const mimeType = attachment.metadata.ContentType || 'image/jpeg';
	return `data:${mimeType};base64,${content}`;
}
