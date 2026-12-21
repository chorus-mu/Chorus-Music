# Chorus Sync Server (Free Cloudflare Workers + Durable Objects)

Zero-login, zero-database WebSocket relay powering **Listen Together** and **Device Link** across Chorus Desktop (Windows, macOS, Linux), Android, and future iOS clients.

## Features
- **No user login required:** Rooms use 6-char codes (+ optional host approval toggle); Device Link uses a 6-char one-time code exchanged for a 43-char random secret stored locally on each device.
- **Free tier compatible:** Uses SQLite-backed Durable Objects (`new_sqlite_classes`). No credit card, no cold-start sleep, automatic `wss://` TLS.
- **Optional avatars:** Supports optional `avatar` URLs on `User` without storing/uploading files.

## One-time deploy (free Cloudflare account)
```bash
cd sync-server
npm install
npx wrangler login
npx wrangler deploy
```
Copy your deployed URL: `wss://chorus-sync.<your-subdomain>.workers.dev/ws` and paste it into Chorus Settings → **Devices / Listen Together** (or set it as `DEFAULT_SERVER` in the app config).

## Local dev
```bash
npm run dev
# Health check: http://localhost:8787/health
# WebSocket:    ws://localhost:8787/ws
```
