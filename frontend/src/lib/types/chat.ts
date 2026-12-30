// Chat related types
export interface ChatMember {
	id: string;
	name: string;
}

export interface Chat {
	id: string;
	name: string;
	members: ChatMember[]; // Member objects with id and name
	createdBy: string;
	createdAt: string;
	updatedAt: string;
	lastMessageAt: string | null; // Timestamp of the last message, null if no messages
	version: number; // Number of the last thing that happened in the chat, 0 if nothing did
}

export interface CreateChatRequest {
	name: string;
}

export type ChatsResponse = Chat[];

// Image attachment types
export interface ImageMetadata {
	ContentType: string;
	filename: string;
}

export interface ImageAttachment {
	id: string;
	content?: string; // base64 content (optional, loaded on demand)
	metadata: ImageMetadata;
	createdBy: string;
	createdAt: string;
}

// Reaction related types
export type ReactionType = 'FUNNY' | 'LIKE' | 'LOVE';

export interface ReactionSummary {
	type: ReactionType;
	count: number;
	users: Array<{
		userId: string;
		username: string;
	}>;
}

// Message related types
export interface Message {
	id: string;
	chatId: string;
	n: number; // Its number in the chat: messages are shown in this order
	version: number; // Of two copies, the one with the higher version is newer
	userId: string;
	username: string;
	message: string;
	images?: ImageAttachment[]; // Optional array of image attachments
	reactions: Record<string, ReactionType>; // By user id
	createdAt: string;
}

export interface PagedMessageResponse {
	messages: Message[]; // Newest first
	version: number; // Number of the last thing that happened in the chat when this was read
	hasMore: boolean; // True if there are older messages
}

export interface ChangesResponse {
	messages: Message[]; // Sent or changed since the number asked for
	version: number;
	tooMany: boolean; // No messages included: load the newest page instead
}

export interface SendMessageRequest {
	id: string; // Made here, and the same when sending again
	message: string;
}

// Invitation related types
export interface Invitation {
	id: string;
	code: string;
	chatId: string;
	chatName: string;
	createdAt: string;
	status: string;
	createdBy: string;
	usedBy: string | null;
}

export interface RedeemInvitationRequest {
	code: string;
}

// Favorite message related types
export interface FavoriteMessage {
	chatId: string;
	messageId: string;
	createdAt: string;
}

export type FavoriteMessagesResponse = FavoriteMessage[];