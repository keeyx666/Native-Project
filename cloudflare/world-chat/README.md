# KeeyX World Chat — Cloudflare Pages

A small, mobile-first World Chat web application and Pages Functions API. It uses the existing Neon PostgreSQL database and the Google Web OAuth client already created for KeeyX World Chat.

## Cloudflare Pages project settings

Create one Pages project from the GitHub repository `keeyx666/Native-Project` with:

| Setting | Value |
| --- | --- |
| Project name | `keeyx-world-chat` |
| Production branch | `KeeyX-World-Chat` |
| Framework preset | `None` |
| Root directory | `cloudflare/world-chat` |
| Build command | `npm install --omit=dev && npm test` |
| Build output directory | `public` |

The `functions/` directory is at the Pages project root (not inside `public/`). Pages automatically bundles those functions alongside the static site.

## Required Pages environment variables

Set these for **Production** and **Preview** as appropriate. Mark credentials as encrypted secrets.

| Variable | Type | Purpose |
| --- | --- | --- |
| `DATABASE_URL` | Secret | Existing Neon Postgres connection string |
| `GOOGLE_WEB_CLIENT_ID` | Plain text | Existing Google OAuth Web application client ID |

The first API request creates the small set of required tables if they do not yet exist (`accounts`, `sessions`, `otp_challenges`, and the Global Chat messages/blocks/reports/mutes tables). Existing rows and accounts are preserved. The Indonesia room constraint is updated idempotently to match migration 046.

### Optional email OTP

Google sign-in works without mail credentials. Email OTP additionally needs:

| Variable | Type |
| --- | --- |
| `OTP_HMAC_SECRET` | Secret, at least 32 bytes |
| `BREVO_API_KEY` | Secret |
| `MAIL_FROM_EMAIL` | Plain text, verified sender address in Brevo |
| `MAIL_FROM_NAME` | Plain text, optional; defaults to KeeyX |
| `OTP_TTL_SECONDS` | Plain text, optional; defaults to 300 |

Cloudflare Workers do not provide a general-purpose SMTP socket. This implementation sends OTP mail through Brevo's HTTPS API; it does not attempt to use SMTP ports 465/587.

## Google OAuth Web client

After the first deployment, add this URL under **Authorized JavaScript origins** in the existing Google OAuth Web application:

`https://keeyx-world-chat.pages.dev`

If Cloudflare requires a different Pages hostname, use the exact hostname shown by Cloudflare instead. No redirect URI is required for the Google Identity Services popup flow used here. Keep the existing client ID secret-free; a web client ID is public by design.

## API compatibility

The Pages Functions expose the same routes used by the KeeyX native World Chat client:

- `POST /v1/auth/session` — Google ID-token verification and session creation.
- `POST /v1/auth/refresh`, `POST /v1/auth/logout`, `POST /v1/auth/logout-all`.
- `GET/POST /v1/chat/messages` — Global and Indonesia rooms, cursor polling, 500-character cap, and per-account send rate limit.
- `POST /v1/chat/reports` and `POST /v1/chat/blocks`.
- `POST /v1/auth/email/otp/request` and `POST /v1/auth/email/otp/verify` — available when the optional Brevo variables are configured.
- `GET /healthz` — database connectivity health check.

The browser keeps the access token in memory only; reloading the page requires a fresh Google sign-in. Chat messages are rendered with text nodes (not HTML), and the API validates room names, message length, report reasons, account IDs, and session tokens.

## Tests

Run:

```sh
npm install
npm test
node --check 'functions/v1/[[path]].js'
```

## Scope and boundaries

This deployment is the World Chat web/API slice, not a replacement for the entire Node.js backend. It does not expose the Wallet, payments, online matchmaking, cloud-save, admin, or VIP-signing APIs. Do not point the whole Android app's shared backend base URL at this Pages project unless those other APIs are separately routed. The existing Android backend source and `main` branch are not modified by this project.
