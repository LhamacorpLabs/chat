#!/bin/sh
# Gives the app its server URLs from the container's environment. nginx runs this before it starts.
set -eu

html=/usr/share/nginx/html
settings=
servers=

for name in PUBLIC_CHAT_API_URL PUBLIC_AUTH_API_URL PUBLIC_AUTH_UI_URL PUBLIC_MQTT_BROKER_URL; do
	eval "url=\${$name:-}"
	url="${url%/}"
	if ! printf '%s' "$url" | grep -Eq '^(https?|wss?)://[A-Za-z0-9.-]+(:[0-9]+)?(/[A-Za-z0-9._/-]*)?$'; then
		echo "Set $name in the container's environment to a URL (now: '$url')" >&2
		exit 1
	fi
	echo "$name=$url"
	settings="$settings$name:\"$url\","
	# The security policy allows whole servers, without a path.
	servers="$servers $(printf '%s' "$url" | sed -E 's#^([a-z]+://[^/]+).*#\1#')"
done

echo "export const env={$settings}" > "$html/_app/env.js"
sed "s#connect-src 'self'#&$servers#" /index.template.html > "$html/index.html"
grep -qF "connect-src 'self'$servers" "$html/index.html"
