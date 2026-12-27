<p align="center">
  <img src="docs/logo.png" alt="Chat" width="96" height="96">
</p>

<h1 align="center">Chat</h1>

<p align="center">
  Real-time chat for the web and the desktop.<br>
  A Spring Boot backend, a SvelteKit frontend and an Electron client for macOS, Windows and Linux.
</p>

<p align="center">
  <a href="https://github.com/LhamacorpLabs/chat/actions/workflows/backend-build.yml"><img alt="Backend Build" src="https://github.com/LhamacorpLabs/chat/actions/workflows/backend-build.yml/badge.svg"></a>
  <a href="https://github.com/LhamacorpLabs/chat/actions/workflows/backend-deploy.yml"><img alt="Backend Release" src="https://github.com/LhamacorpLabs/chat/actions/workflows/backend-deploy.yml/badge.svg"></a>
  <a href="https://github.com/LhamacorpLabs/chat/actions/workflows/frontend-build.yml"><img alt="Frontend Build" src="https://github.com/LhamacorpLabs/chat/actions/workflows/frontend-build.yml/badge.svg"></a>
  <a href="https://github.com/LhamacorpLabs/chat/actions/workflows/frontend-deploy.yml"><img alt="Frontend Deploy" src="https://github.com/LhamacorpLabs/chat/actions/workflows/frontend-deploy.yml/badge.svg"></a>
  <a href="https://github.com/LhamacorpLabs/chat/actions/workflows/desktop-release.yml"><img alt="Desktop Release" src="https://github.com/LhamacorpLabs/chat/actions/workflows/desktop-release.yml/badge.svg"></a>
</p>

## Structure

- `backend/` — Java/Spring Boot API (MongoDB, MQTT)
- `frontend/` — SvelteKit web app; `frontend/electron/` wraps it as the desktop client

See [`frontend/README.md`](frontend/README.md) for keyboard shortcuts and chat commands.

## Notifications

The web app can notify while it is closed (Web Push). On iPhone and iPad (iOS 16.4+), add it to the
Home Screen first, open it from there and choose **Enable notifications** in the account menu.

The backend needs a VAPID key pair, generated once with `npx web-push generate-vapid-keys` and set as
`push_public_key` and `push_private_key`. Without them the option is hidden. `push_subject` (a
`mailto:` or `https:` contact for the push services) defaults to `https://chat.lhamacorp.com`.
The backend must be able to reach the push services over HTTPS (such as `*.push.apple.com`).

## Development

```sh
# backend
./gradlew :backend:bootRun

# frontend
cd frontend && cp .env.example .env && npm install && npm run dev

# desktop client (dev, with hot reload)
cd frontend && npm run electron:dev
```
