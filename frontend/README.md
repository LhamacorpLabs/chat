# Lhama Chat

Real-time chat app built with SvelteKit. Available as web app and native desktop client (macOS, Windows, Linux).

## Setup

```bash
cp .env.example .env
npm install
npm run dev
```

## Docker

The image has no server URLs built in. Set all four in the container's environment; it doesn't start without them.
Browsers connect to them directly, so use addresses they can reach, and `https`/`wss` if the app itself is on `https`.

```yaml
environment:
  - PUBLIC_CHAT_API_URL=https://chat-api.example.com
  - PUBLIC_AUTH_API_URL=https://auth.example.com
  - PUBLIC_AUTH_UI_URL=https://login.example.com
  - PUBLIC_MQTT_BROKER_URL=wss://mqtt.example.com
```

## Desktop Client (Electron)

```bash
npm run electron:dev     # dev with hot reload
npm run electron:build   # production build (electron-builder)
```

## Scripts

| Command | Description |
|---------|-------------|
| `npm run dev` | Start dev server |
| `npm run build` | Production build |
| `npm test` | Run tests |
| `npm run electron:dev` | Desktop dev mode |
| `npm run electron:build` | Desktop production build |

## Keyboard Shortcuts

**Main page:** `↑↓` navigate chats, `Enter` open, `c` create, `j` join

**Chat:** `i` focus input, `r` reply, `↑↓` navigate messages, `Esc` leave, `Ctrl+q` unfocus input

## Chat Commands

Type these in a chat's message input. Anything else starting with `/` is sent as a normal message.

| Command | Description |
|---------|-------------|
| `/help` | List the available commands |
| `/version` | Show the app version |
| `/update` | Check for a new desktop app version |
| `/mute [on\|off]` | Mute or unmute notifications for the current chat (no argument toggles) |
| `/theme [name]` | Switch theme, or list the themes |
| `/clear-cache` | Clear cached display data and reload (stays signed in) |

Debug mode is hidden until you turn it on with `/debug on` (`/debug off` turns it back off, and `/debug` toggles). While it is on, the debug panel is available from the menu or with `Ctrl/⌘ + Shift + D`.
