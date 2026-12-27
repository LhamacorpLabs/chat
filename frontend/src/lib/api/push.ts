import { PUBLIC_CHAT_API_URL } from '$app/env/public';

const PUSH_API_URL = `${PUBLIC_CHAT_API_URL || 'http://localhost:8080'}/api/push`;
const TIMEOUT_MS = 15000;

async function pushFetch(token: string, path: string, method = 'GET', body?: unknown): Promise<Response> {
	const response = await fetch(`${PUSH_API_URL}/${path}`, {
		method,
		headers: {
			'Authorization': `Bearer ${token}`,
			...(body ? { 'Content-Type': 'application/json' } : {})
		},
		body: body ? JSON.stringify(body) : undefined,
		signal: AbortSignal.timeout(TIMEOUT_MS)
	});
	if (!response.ok) {
		throw new Error(`Push request failed: ${response.status}`);
	}
	return response;
}

/** Null when the server has no VAPID keys configured. */
export async function fetchPushKey(token: string): Promise<string | null> {
	const response = await pushFetch(token, 'key');
	return (await response.json()).publicKey ?? null;
}

export async function savePushSubscription(token: string, subscription: PushSubscription, mutedChatIds: string[]): Promise<void> {
	const { endpoint, keys } = subscription.toJSON();
	await pushFetch(token, 'subscriptions', 'PUT', { endpoint, keys, mutedChatIds });
}

export async function deletePushSubscription(token: string, endpoint: string): Promise<void> {
	await pushFetch(token, 'subscriptions', 'DELETE', { endpoint });
}
