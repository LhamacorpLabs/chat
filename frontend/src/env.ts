import { defineEnvVars } from '@sveltejs/kit/env';

// Read when the app starts, from /_app/env.js. The build writes that file; in the Docker image
// it is written when a container starts (docker-entrypoint.sh).
// Unset variables resolve to an empty string so callers can apply their own defaults.
const atStart = { public: true, static: false, schema: (value: string | undefined) => value ?? '' };

export const variables = defineEnvVars({
	PUBLIC_CHAT_API_URL: atStart,
	PUBLIC_AUTH_API_URL: atStart,
	PUBLIC_AUTH_UI_URL: atStart,
	PUBLIC_MQTT_BROKER_URL: atStart
});
