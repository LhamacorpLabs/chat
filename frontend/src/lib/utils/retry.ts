/** An answer from the server that says the request failed. */
export class ApiError extends Error {
	constructor(message: string, readonly status: number) {
		super(message);
		this.name = 'ApiError';
	}
}

// Long enough for a load balancer to stop using a backend that went away.
const RETRY_DELAYS_MS = [500, 1500, 4000];

/**
 * Repeats a request that got no answer or a server error, which may reach another backend the next
 * time. Only for requests that are safe to repeat. What the server refuses isn't tried again.
 */
export async function withRetry<T>(request: () => Promise<T>, delays: number[] = RETRY_DELAYS_MS): Promise<T> {
	for (const delay of delays) {
		try {
			return await request();
		} catch (error) {
			if (error instanceof ApiError && error.status < 500) throw error;
			await new Promise((resolve) => setTimeout(resolve, delay));
		}
	}
	return request();
}
