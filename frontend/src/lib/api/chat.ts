import type { Chat, CreateChatRequest, ChatsResponse, PagedMessageResponse, ChangesResponse, Message, SendMessageRequest, Invitation, RedeemInvitationRequest, LoadedImage, FavoriteMessagesResponse, ReactionType } from '../types/chat';
import { PUBLIC_CHAT_API_URL } from '$app/env/public';
import { authStore, refreshToken } from '../stores/auth';
import { redirectToLogin } from '../utils/authRedirect';
import { ApiError, withRetry } from '../utils/retry';
import { get } from 'svelte/store';

const CHAT_API_URL = `${PUBLIC_CHAT_API_URL || 'http://localhost:8080'}/api/chats`;
const IMAGE_API_URL = `${PUBLIC_CHAT_API_URL || 'http://localhost:8080'}/api/images`;

const DEFAULT_TIMEOUT_MS = 15000;
const UPLOAD_TIMEOUT_MS = 60_000;

// A single 401 isn't proof the session is dead (cold starts, clock skew). refreshToken()
// only clears the session when the auth server rejects it, so redirect only if it did.
async function handleUnauthorized(response: Response): Promise<void> {
	if (response.status !== 401) return;

	await refreshToken();

	if (!get(authStore).token) {
		redirectToLogin();
	}
}

// For endpoints that answer without a body.
const noContent = async () => undefined;

interface ApiFetchOptions {
	method?: string;
	headers?: Record<string, string>;
	body?: BodyInit;
	/** Prefix used in the thrown error, e.g. "Failed to fetch chats" -> "Failed to fetch chats: 404" */
	errorMessage: string;
	timeoutMs?: number;
	/** Gets the result out of the response. JSON unless given. */
	read?: (response: Response) => Promise<unknown>;
}

// Reads are repeated when they fail. Of the writes, only those that are safe to repeat are, by their callers.
function apiFetch<T>(token: string, url: string, options: ApiFetchOptions): Promise<T> {
	const request = () => fetchOnce<T>(token, url, options);
	return options.method ? request() : withRetry(request);
}

// Adds the bearer token and a timeout, and throws "<errorMessage>: <status>" on failure
// (the UI and tests match on that format).
async function fetchOnce<T>(token: string, url: string, options: ApiFetchOptions): Promise<T> {
	const { method = 'GET', headers, body, errorMessage, timeoutMs = DEFAULT_TIMEOUT_MS, read = (r) => r.json() } = options;

	const controller = new AbortController();
	const timeoutId = setTimeout(() => controller.abort(), timeoutMs);

	let response: Response;
	try {
		response = await fetch(url, {
			method,
			headers: {
				'Authorization': `Bearer ${token}`,
				...headers
			},
			body,
			signal: controller.signal
		});
	} catch (error) {
		if (error instanceof DOMException && error.name === 'AbortError') {
			throw new Error(`${errorMessage}: timed out`, { cause: error });
		}
		throw error;
	} finally {
		clearTimeout(timeoutId);
	}

	if (!response.ok) {
		await handleUnauthorized(response);
		throw new ApiError(`${errorMessage}: ${response.status}`, response.status);
	}

	return (await read(response)) as T;
}

export async function fetchChats(token: string): Promise<ChatsResponse> {
	return apiFetch<ChatsResponse>(token, CHAT_API_URL, {
		errorMessage: 'Failed to fetch chats'
	});
}

export async function createChat(token: string, chatData: CreateChatRequest): Promise<Chat> {
	return apiFetch<Chat>(token, CHAT_API_URL, {
		method: 'POST',
		headers: { 'Content-Type': 'application/json' },
		body: JSON.stringify(chatData),
		errorMessage: 'Failed to create chat'
	});
}

export async function fetchMessages(token: string, chatId: string, before?: number, limit = 50): Promise<PagedMessageResponse> {
	const from = before === undefined ? '' : `&before=${before}`;
	return apiFetch<PagedMessageResponse>(token, `${CHAT_API_URL}/${chatId}/messages?limit=${limit}${from}`, {
		errorMessage: 'Failed to fetch messages'
	});
}

export async function fetchChanges(token: string, chatId: string, after: number): Promise<ChangesResponse> {
	return apiFetch<ChangesResponse>(token, `${CHAT_API_URL}/${chatId}/messages/changes?after=${after}`, {
		errorMessage: 'Failed to fetch changes'
	});
}

export async function sendMessage(token: string, chatId: string, messageData: SendMessageRequest): Promise<Message> {
	return apiFetch<Message>(token, `${CHAT_API_URL}/${chatId}/messages`, {
		method: 'POST',
		headers: { 'Content-Type': 'application/json' },
		body: JSON.stringify(messageData),
		errorMessage: 'Failed to send message'
	});
}

export async function createInvitation(token: string, chatId: string): Promise<Invitation> {
	return apiFetch<Invitation>(token, `${CHAT_API_URL}/${chatId}/invitations`, {
		method: 'POST',
		errorMessage: 'Failed to create invitation'
	});
}

export async function redeemInvitation(token: string, invitationData: RedeemInvitationRequest): Promise<any> {
	return apiFetch<any>(token, `${CHAT_API_URL}/invitations/redeem`, {
		method: 'POST',
		headers: { 'Content-Type': 'application/json' },
		body: JSON.stringify(invitationData),
		errorMessage: 'Failed to redeem invitation'
	});
}

export async function deleteMessage(token: string, chatId: string, messageId: string): Promise<Message> {
	return apiFetch<Message>(token, `${CHAT_API_URL}/${chatId}/messages/${messageId}`, {
		method: 'DELETE',
		errorMessage: 'Failed to delete message'
	});
}

export async function toggleMessageFavorite(token: string, chatId: string, messageId: string): Promise<void> {
	return apiFetch<void>(token, `${CHAT_API_URL}/${chatId}/messages/${messageId}/favorites`, {
		method: 'PUT',
		errorMessage: 'Failed to toggle message favorite',
		read: noContent
	});
}

/** Sets the user's reaction, or removes it if none is given. */
export async function reactToMessage(token: string, chatId: string, messageId: string, reactionType?: ReactionType): Promise<Message> {
	const type = reactionType ? `?type=${reactionType}` : '';
	return apiFetch<Message>(token, `${CHAT_API_URL}/${chatId}/messages/${messageId}/reacts${type}`, {
		method: 'PUT',
		errorMessage: 'Failed to react to message'
	});
}

export async function fetchFavoriteMessages(token: string, chatId: string): Promise<FavoriteMessagesResponse> {
	return apiFetch<FavoriteMessagesResponse>(token, `${CHAT_API_URL}/${chatId}/messages/favorites`, {
		errorMessage: 'Failed to fetch favorite messages'
	});
}

export async function deleteChat(token: string, chatId: string): Promise<void> {
	return apiFetch<void>(token, `${CHAT_API_URL}/${chatId}`, {
		method: 'DELETE',
		errorMessage: 'Failed to delete chat',
		read: noContent
	});
}

export async function leaveChat(token: string, chatId: string, userId: string): Promise<void> {
	return apiFetch<void>(token, `${CHAT_API_URL}/${chatId}/members/${userId}/remove`, {
		method: 'PUT',
		errorMessage: 'Failed to leave chat',
		read: noContent
	});
}

export async function uploadImage(token: string, file: File): Promise<{ id: string }> {
	const formData = new FormData();
	formData.append('file', file);

	return apiFetch<{ id: string }>(token, IMAGE_API_URL, {
		method: 'POST',
		body: formData,
		errorMessage: 'Failed to upload image',
		timeoutMs: UPLOAD_TIMEOUT_MS
	});
}

async function readImage(id: string, response: Response): Promise<LoadedImage> {
	const encodedName = /filename\*=UTF-8''([^;]+)/i.exec(response.headers.get('Content-Disposition') ?? '')?.[1];
	return { id, src: await toDataUrl(await response.blob()), filename: encodedName ? decodeURIComponent(encodedName) : 'image' };
}

// Unlike an object URL, a data URL doesn't have to be released when nothing shows it anymore.
function toDataUrl(blob: Blob): Promise<string> {
	return new Promise((resolve, reject) => {
		const reader = new FileReader();
		reader.onload = () => resolve(reader.result as string);
		reader.onerror = () => reject(reader.error);
		reader.readAsDataURL(blob);
	});
}

// Image content never changes for an id, so loaded images are kept (most recently
// used first out of the cache) instead of being downloaded again on every render.
const IMAGE_CACHE_SIZE = 50;
const imageCache = new Map<string, Promise<LoadedImage>>();

export function getImage(token: string, imageId: string): Promise<LoadedImage> {
	const cached = imageCache.get(imageId);
	if (cached) {
		imageCache.delete(imageId);
		imageCache.set(imageId, cached);
		return cached;
	}

	const request = apiFetch<LoadedImage>(token, `${IMAGE_API_URL}/${imageId}`, {
		errorMessage: 'Failed to get image',
		read: (response) => readImage(imageId, response)
	}).catch(error => {
		imageCache.delete(imageId);
		throw error;
	});

	imageCache.set(imageId, request);
	if (imageCache.size > IMAGE_CACHE_SIZE) {
		imageCache.delete(imageCache.keys().next().value!);
	}
	return request;
}

export function clearImageCache() {
	imageCache.clear();
}
