# Chat

Real-time chat: a Spring Boot backend and a SvelteKit frontend that also ships as a native desktop client (Electron) for macOS, Windows and Linux.

[![Backend Build](https://github.com/LhamacorpLabs/chat/actions/workflows/backend-build.yml/badge.svg)](https://github.com/LhamacorpLabs/chat/actions/workflows/backend-build.yml)
[![Backend Release](https://github.com/LhamacorpLabs/chat/actions/workflows/backend-deploy.yml/badge.svg)](https://github.com/LhamacorpLabs/chat/actions/workflows/backend-deploy.yml)
[![Frontend Build](https://github.com/LhamacorpLabs/chat/actions/workflows/frontend-build.yml/badge.svg)](https://github.com/LhamacorpLabs/chat/actions/workflows/frontend-build.yml)
[![Frontend Deploy](https://github.com/LhamacorpLabs/chat/actions/workflows/frontend-deploy.yml/badge.svg)](https://github.com/LhamacorpLabs/chat/actions/workflows/frontend-deploy.yml)
[![Desktop Release](https://github.com/LhamacorpLabs/chat/actions/workflows/desktop-release.yml/badge.svg)](https://github.com/LhamacorpLabs/chat/actions/workflows/desktop-release.yml)

## Structure

- `backend/` — Java/Spring Boot API (MongoDB, MQTT)
- `frontend/` — SvelteKit web app; `frontend/electron/` wraps it as the desktop client

See [`frontend/README.md`](frontend/README.md) for keyboard shortcuts and chat commands.

## Development

```sh
# backend
./gradlew :backend:bootRun

# frontend
cd frontend && cp .env.example .env && npm install && npm run dev

# desktop client (dev, with hot reload)
cd frontend && npm run electron:dev
```
