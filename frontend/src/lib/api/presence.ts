import { PUBLIC_CHAT_API_URL } from '$app/env/public';

const API_URL = `${PUBLIC_CHAT_API_URL || 'http://localhost:8080'}/api`;
const TIMEOUT_MS = 15000;

// keepalive lets a request finish while the page is being closed or put in the background.
async function presenceFetch(token: string, path: string, method: string, body?: unknown): Promise<void> {
	const response = await fetch(`${API_URL}/${path}`, {
		method,
		headers: {
			'Authorization': `Bearer ${token}`,
			...(body ? { 'Content-Type': 'application/json' } : {})
		},
		body: body ? JSON.stringify(body) : undefined,
		keepalive: true,
		signal: AbortSignal.timeout(TIMEOUT_MS)
	});
	if (!response.ok) {
		throw new Error(`Presence request failed: ${response.status}`);
	}
}

export function sendActive(token: string, deviceId: string): Promise<void> {
	return presenceFetch(token, `presence/${deviceId}`, 'PUT');
}

export function sendInactive(token: string, deviceId: string): Promise<void> {
	return presenceFetch(token, `presence/${deviceId}`, 'DELETE');
}

export function sendRead(token: string, chatId: string, lastReadAt: string): Promise<void> {
	return presenceFetch(token, `chats/${encodeURIComponent(chatId)}/read`, 'PUT', { lastReadAt });
}
