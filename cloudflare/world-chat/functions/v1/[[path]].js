import { neon } from "@neondatabase/serverless";
import {
  clampInt, isChatAccountId, normalizeChatBody, normalizeChatReport, normalizeChatRoom, safeEmail
} from "../lib/validation.js";

const schemaPromises = new Map();
const ACCESS_TTL_SECONDS = 900;
const REFRESH_TTL_DAYS = 30;
const MAX_BODY_BYTES = 16 * 1024;

export async function onRequest({ request, env }) {
  if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders() });
  if (!env.DATABASE_URL) return json({ error: "database_not_configured" }, 503);
  try {
    const sql = neon(env.DATABASE_URL);
    await ensureSchema(sql, env.DATABASE_URL);
    const path = new URL(request.url).pathname;
    if (path === "/v1/auth/session" && request.method === "POST") return await googleSession(request, env, sql);
    if (path === "/v1/auth/email/otp/request" && request.method === "POST") return await otpRequest(request, env, sql);
    if (path === "/v1/auth/email/otp/verify" && request.method === "POST") return await otpVerify(request, env, sql);
    if (path === "/v1/auth/refresh" && request.method === "POST") return await refreshSession(request, sql);
    if (path === "/v1/auth/logout" && request.method === "POST") return await logoutSession(request, sql);
    if (path === "/v1/auth/logout-all" && request.method === "POST") return await logoutAll(request, sql);
    if (path === "/v1/chat/messages" && request.method === "GET") return await chatMessages(request, sql);
    if (path === "/v1/chat/messages" && request.method === "POST") return await chatSend(request, sql);
    if (path === "/v1/chat/reports" && request.method === "POST") return await chatReport(request, sql);
    if (path === "/v1/chat/blocks" && request.method === "POST") return await chatBlock(request, sql);
    return json({ error: "not_found" }, 404);
  } catch (error) {
    const message = String(error?.message || "");
    if (message === "invalid_json_body" || message === "request_body_too_large") return json({ error: message }, 400);
    console.error("world_chat_request_failed", { name: error?.name || "Error" });
    return json({ error: "server_error" }, 500);
  }
}

async function ensureSchema(sql, databaseUrl) {
  if (schemaPromises.has(databaseUrl)) return schemaPromises.get(databaseUrl);
  const pending = (async () => {
    await sql`CREATE TABLE IF NOT EXISTS accounts (
      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
      email TEXT UNIQUE,
      google_subject TEXT UNIQUE,
      created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
      vip_active BOOLEAN NOT NULL DEFAULT false,
      vip_expires_at BIGINT NOT NULL DEFAULT 0,
      CHECK (email IS NULL OR length(email) <= 254)
    )`;
    await sql`CREATE TABLE IF NOT EXISTS sessions (
      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
      account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
      access_hash TEXT NOT NULL UNIQUE,
      refresh_hash TEXT NOT NULL UNIQUE,
      access_expires_at BIGINT NOT NULL,
      refresh_expires_at BIGINT NOT NULL,
      revoked_at TIMESTAMPTZ,
      created_at TIMESTAMPTZ NOT NULL DEFAULT now()
    )`;
    await sql`CREATE INDEX IF NOT EXISTS sessions_account_idx ON sessions(account_id)`;
    await sql`CREATE TABLE IF NOT EXISTS otp_challenges (
      id UUID PRIMARY KEY,
      email TEXT NOT NULL,
      code_hmac TEXT NOT NULL,
      expires_at BIGINT NOT NULL,
      attempts INTEGER NOT NULL DEFAULT 0,
      consumed_at TIMESTAMPTZ,
      created_at TIMESTAMPTZ NOT NULL DEFAULT now()
    )`;
    await sql`CREATE INDEX IF NOT EXISTS otp_email_created_idx ON otp_challenges(email, created_at DESC)`;
    await sql`CREATE TABLE IF NOT EXISTS global_chat_messages (
      id BIGSERIAL PRIMARY KEY,
      account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
      room_key TEXT NOT NULL DEFAULT 'global',
      body TEXT NOT NULL CHECK (char_length(body) BETWEEN 1 AND 500),
      created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
      deleted_at TIMESTAMPTZ,
      CHECK (room_key = 'global' OR room_key = 'indonesia' OR room_key ~ '^(division|competition):[A-Za-z0-9._:-]{1,64}$')
    )`;
    await sql`ALTER TABLE global_chat_messages DROP CONSTRAINT IF EXISTS global_chat_messages_room_key_check`;
    await sql`ALTER TABLE global_chat_messages ADD CONSTRAINT global_chat_messages_room_key_check
      CHECK (room_key IN ('global','indonesia') OR room_key ~ '^(division|competition):[A-Za-z0-9._:-]{1,64}$')`;
    await sql`CREATE INDEX IF NOT EXISTS global_chat_room_cursor_idx
      ON global_chat_messages(room_key, id DESC) WHERE deleted_at IS NULL`;
    await sql`CREATE INDEX IF NOT EXISTS global_chat_account_rate_idx
      ON global_chat_messages(account_id, created_at DESC)`;
    await sql`CREATE TABLE IF NOT EXISTS global_chat_blocks (
      account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
      blocked_account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
      created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
      PRIMARY KEY(account_id, blocked_account_id),
      CHECK(account_id <> blocked_account_id)
    )`;
    await sql`CREATE TABLE IF NOT EXISTS global_chat_reports (
      id BIGSERIAL PRIMARY KEY,
      reporter_account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
      message_id BIGINT NOT NULL REFERENCES global_chat_messages(id) ON DELETE CASCADE,
      reason TEXT NOT NULL CHECK (reason IN ('spam','harassment','hate','inappropriate','other')),
      details TEXT NOT NULL DEFAULT '' CHECK (char_length(details) <= 300),
      status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open','reviewing','resolved','dismissed')),
      created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
      UNIQUE(reporter_account_id, message_id)
    )`;
    await sql`CREATE INDEX IF NOT EXISTS global_chat_reports_queue_idx
      ON global_chat_reports(status, created_at DESC)`;
    await sql`CREATE TABLE IF NOT EXISTS global_chat_mutes (
      account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
      muted_until TIMESTAMPTZ NOT NULL,
      reason TEXT NOT NULL DEFAULT 'moderation',
      created_at TIMESTAMPTZ NOT NULL DEFAULT now()
    )`;
  })();
  schemaPromises.set(databaseUrl, pending);
  try {
    await pending;
  } catch (error) {
    schemaPromises.delete(databaseUrl);
    throw error;
  }
}

async function googleSession(request, env, sql) {
  const input = await readJson(request);
  if (input.provider !== "google" || typeof input.identity_token !== "string"
      || input.identity_token.length < 100 || input.identity_token.length > 16384) {
    return json({ error: "invalid_identity_token" }, 400);
  }
  if (!env.GOOGLE_WEB_CLIENT_ID) return json({ error: "google_auth_not_configured" }, 503);

  const verifyUrl = new URL("https://oauth2.googleapis.com/tokeninfo");
  verifyUrl.searchParams.set("id_token", input.identity_token);
  const response = await fetch(verifyUrl, { headers: { Accept: "application/json" }, redirect: "error" });
  if (!response.ok) return json({ error: "invalid_identity_token" }, 401);
  const claims = await response.json();
  const now = Math.floor(Date.now() / 1000);
  if (claims.aud !== env.GOOGLE_WEB_CLIENT_ID
      || !["accounts.google.com", "https://accounts.google.com"].includes(claims.iss)
      || !claims.sub || typeof claims.sub !== "string" || claims.sub.length > 255
      || !(claims.email_verified === true || claims.email_verified === "true") || !safeEmail(claims.email)
      || !Number.isFinite(Number(claims.exp)) || Number(claims.exp) <= now) {
    return json({ error: "invalid_identity_token" }, 401);
  }

  const email = safeEmail(claims.email);
  const matches = await sql`SELECT id, google_subject FROM accounts
    WHERE google_subject = ${claims.sub} OR lower(email) = ${email}
    ORDER BY CASE WHEN google_subject = ${claims.sub} THEN 0 ELSE 1 END
    LIMIT 2`;
  if (matches.length > 1) return json({ error: "account_link_conflict" }, 409);

  let accountId;
  if (matches.length === 1) {
    const account = matches[0];
    if (account.google_subject && account.google_subject !== claims.sub) {
      return json({ error: "account_link_conflict" }, 409);
    }
    const updated = await sql`UPDATE accounts SET google_subject = ${claims.sub}, email = ${email}
      WHERE id = ${account.id} RETURNING id`;
    accountId = updated[0]?.id;
  } else {
    const inserted = await sql`INSERT INTO accounts(email, google_subject)
      VALUES (${email}, ${claims.sub}) RETURNING id`;
    accountId = inserted[0]?.id;
  }
  if (!accountId) return json({ error: "account_unavailable" }, 409);
  return json(await issueSession(sql, accountId), 200);
}

async function issueSession(sql, accountId) {
  const accessToken = randomToken();
  const refreshToken = randomToken();
  const now = epoch();
  const expiresAt = now + ACCESS_TTL_SECONDS;
  const refreshExpiresAt = now + REFRESH_TTL_DAYS * 86400;
  await sql`INSERT INTO sessions(account_id, access_hash, refresh_hash, access_expires_at, refresh_expires_at)
    VALUES (${accountId}, ${await shaHex(accessToken)}, ${await shaHex(refreshToken)}, ${expiresAt}, ${refreshExpiresAt})`;
  return { account_id: accountId, access_token: accessToken, refresh_token: refreshToken, expires_at: expiresAt };
}

async function refreshSession(request, sql) {
  const input = await readJson(request);
  if (typeof input.refresh_token !== "string" || input.refresh_token.length > 8192 || !input.refresh_token) {
    return json({ error: "invalid_refresh_token" }, 400);
  }
  const accessToken = randomToken();
  const refreshToken = randomToken();
  const now = epoch();
  const expiresAt = now + ACCESS_TTL_SECONDS;
  const refreshExpiresAt = now + REFRESH_TTL_DAYS * 86400;
  const oldHash = await shaHex(input.refresh_token);
  const [accessHash, refreshHash] = await Promise.all([shaHex(accessToken), shaHex(refreshToken)]);
  const rows = await sql`WITH old_session AS (
      UPDATE sessions SET revoked_at = now()
      WHERE refresh_hash = ${oldHash} AND revoked_at IS NULL AND refresh_expires_at > ${now}
      RETURNING account_id
    ), new_session AS (
      INSERT INTO sessions(account_id, access_hash, refresh_hash, access_expires_at, refresh_expires_at)
      SELECT account_id, ${accessHash}, ${refreshHash}, ${expiresAt}, ${refreshExpiresAt}
      FROM old_session
      RETURNING account_id
    )
    SELECT account_id FROM new_session`;
  if (!rows.length) return json({ error: "invalid_refresh_token" }, 401);
  return json({ account_id: rows[0].account_id, access_token: accessToken, refresh_token: refreshToken, expires_at: expiresAt });
}

async function logoutSession(request, sql) {
  const input = await readJson(request);
  const bearer = bearerToken(request);
  const tokens = [];
  if (typeof input.access_token === "string" && input.access_token.length <= 8192) tokens.push(input.access_token);
  if (typeof input.refresh_token === "string" && input.refresh_token.length <= 8192) tokens.push(input.refresh_token);
  if (bearer && bearer.length <= 8192) tokens.push(bearer);
  if (!tokens.length) return json({ error: "missing_session_token" }, 400);
  const hashes = await Promise.all(tokens.map(shaHex));
  await sql`UPDATE sessions SET revoked_at = COALESCE(revoked_at, now())
    WHERE access_hash = ANY(${hashes}::text[]) OR refresh_hash = ANY(${hashes}::text[])`;
  return json({ revoked: true }, 200);
}

async function logoutAll(request, sql) {
  const account = await authenticatedAccount(request, sql);
  if (!account) return json({ error: "unauthorized" }, 401);
  await sql`UPDATE sessions SET revoked_at = COALESCE(revoked_at, now()) WHERE account_id = ${account.id}`;
  return json({ revoked: true }, 200);
}

async function authenticatedAccount(request, sql) {
  const token = bearerToken(request);
  if (!token || token.length > 8192) return null;
  const hash = await shaHex(token);
  const rows = await sql`SELECT a.id, a.email FROM sessions s
    JOIN accounts a ON a.id = s.account_id
    WHERE s.access_hash = ${hash} AND s.revoked_at IS NULL
      AND s.access_expires_at > ${epoch()} LIMIT 1`;
  return rows[0] || null;
}

async function chatMessages(request, sql) {
  const account = await authenticatedAccount(request, sql);
  if (!account) return json({ error: "unauthorized" }, 401);
  const url = new URL(request.url);
  const room = normalizeChatRoom(url.searchParams.get("room") || "global");
  if (!room) return json({ error: "invalid_chat_room" }, 400);
  const afterRaw = url.searchParams.get("after_id") || "0";
  if (!/^\d{1,15}$/.test(afterRaw)) return json({ error: "invalid_chat_cursor" }, 400);
  const afterId = Number(afterRaw);
  if (!Number.isSafeInteger(afterId)) return json({ error: "invalid_chat_cursor" }, 400);
  const limit = clampInt(url.searchParams.get("limit"), 50, 1, 100);
  let rows;
  if (afterId > 0) {
    rows = await sql`SELECT m.id, m.account_id AS author_account_id, m.room_key, m.body, m.created_at,
        'Player-' || upper(substr(replace(m.account_id::text, '-', ''), 1, 6)) AS author_name
      FROM global_chat_messages m
      WHERE m.room_key = ${room} AND m.deleted_at IS NULL AND m.id > ${afterId}
        AND NOT EXISTS (SELECT 1 FROM global_chat_blocks b
          WHERE b.account_id = ${account.id} AND b.blocked_account_id = m.account_id)
      ORDER BY m.id ASC LIMIT ${limit}`;
  } else {
    rows = await sql`SELECT * FROM (
        SELECT m.id, m.account_id AS author_account_id, m.room_key, m.body, m.created_at,
          'Player-' || upper(substr(replace(m.account_id::text, '-', ''), 1, 6)) AS author_name
        FROM global_chat_messages m
        WHERE m.room_key = ${room} AND m.deleted_at IS NULL
          AND NOT EXISTS (SELECT 1 FROM global_chat_blocks b
            WHERE b.account_id = ${account.id} AND b.blocked_account_id = m.account_id)
        ORDER BY m.id DESC LIMIT ${limit}
      ) latest ORDER BY id ASC`;
  }
  return json({ room, messages: rows, server_time: new Date().toISOString() });
}

async function chatSend(request, sql) {
  const account = await authenticatedAccount(request, sql);
  if (!account) return json({ error: "unauthorized" }, 401);
  const input = await readJson(request);
  const room = normalizeChatRoom(input.room || "global");
  const message = normalizeChatBody(input.body);
  if (!room) return json({ error: "invalid_chat_room" }, 400);
  if (!message) return json({ error: "invalid_chat_message" }, 400);

  const rows = await sql`WITH account_lock AS MATERIALIZED (
      SELECT pg_advisory_xact_lock(hashtextextended(${account.id}, 0))
    ), active_mute AS MATERIALIZED (
      SELECT muted_until FROM global_chat_mutes
      WHERE account_id = ${account.id} AND muted_until > now()
    ), recent AS MATERIALIZED (
      SELECT count(*)::int AS count FROM global_chat_messages, account_lock
      WHERE account_id = ${account.id} AND created_at > now() - interval '10 seconds'
    ), inserted AS (
      INSERT INTO global_chat_messages(account_id, room_key, body)
      SELECT ${account.id}, ${room}, ${message}
      FROM account_lock
      WHERE NOT EXISTS (SELECT 1 FROM active_mute)
        AND (SELECT count FROM recent) < 4
      RETURNING id, account_id AS author_account_id, room_key, body, created_at,
        'Player-' || upper(substr(replace(account_id::text, '-', ''), 1, 6)) AS author_name
    )
    SELECT (SELECT muted_until FROM active_mute) AS muted_until,
      (SELECT count FROM recent) AS recent_count,
      (SELECT to_jsonb(inserted) FROM inserted) AS message`;
  const result = rows[0] || {};
  if (result.muted_until) return json({ error: "chat_muted", muted_until: result.muted_until }, 403);
  if (Number(result.recent_count || 0) >= 4) return json({ error: "chat_rate_limited", retry_after_seconds: 10 }, 429);
  if (!result.message) return json({ error: "chat_send_failed" }, 500);
  return json({ message: result.message }, 201);
}

async function chatReport(request, sql) {
  const account = await authenticatedAccount(request, sql);
  if (!account) return json({ error: "unauthorized" }, 401);
  const input = await readJson(request);
  const messageId = Number(input.message_id);
  const reason = normalizeChatReport(input.reason);
  const details = typeof input.details === "string" ? input.details.trim() : "";
  if (!Number.isSafeInteger(messageId) || messageId < 1 || !reason || details.length > 300) {
    return json({ error: "invalid_chat_report" }, 400);
  }
  const message = await sql`SELECT account_id FROM global_chat_messages WHERE id = ${messageId} AND deleted_at IS NULL LIMIT 1`;
  if (!message.length) return json({ error: "message_not_found" }, 404);
  if (message[0].account_id === account.id) return json({ error: "cannot_report_own_message" }, 400);
  const reported = await sql`INSERT INTO global_chat_reports(reporter_account_id, message_id, reason, details)
    VALUES (${account.id}, ${messageId}, ${reason}, ${details})
    ON CONFLICT(reporter_account_id, message_id) DO NOTHING RETURNING id`;
  if (!reported.length) return json({ error: "already_reported" }, 409);
  return json({ reported: true, report_id: reported[0].id }, 201);
}

async function chatBlock(request, sql) {
  const account = await authenticatedAccount(request, sql);
  if (!account) return json({ error: "unauthorized" }, 401);
  const input = await readJson(request);
  const target = input.blocked_account_id;
  if (!isChatAccountId(target) || target === account.id) return json({ error: "invalid_chat_block" }, 400);
  await sql`INSERT INTO global_chat_blocks(account_id, blocked_account_id)
    VALUES (${account.id}, ${target})
    ON CONFLICT(account_id, blocked_account_id) DO NOTHING`;
  return json({ blocked: true }, 200);
}

async function otpRequest(request, env, sql) {
  if (!env.BREVO_API_KEY || !env.OTP_HMAC_SECRET || new TextEncoder().encode(env.OTP_HMAC_SECRET).length < 32) {
    return json({ error: "email_otp_not_configured" }, 503);
  }
  const input = await readJson(request);
  const email = safeEmail(input.email);
  if (!email) return json({ error: "invalid_email" }, 400);
  const recent = await sql`SELECT count(*)::int AS count FROM otp_challenges
    WHERE email = ${email} AND created_at > now() - interval '1 hour'`;
  if (Number(recent[0]?.count || 0) >= 5) return json({ error: "otp_rate_limited" }, 429);

  const challengeId = crypto.randomUUID();
  const code = String(randomInt(100000, 999999));
  const expiresAt = epoch() + clampInt(env.OTP_TTL_SECONDS, 300, 120, 600);
  const digest = await hmacHex(env.OTP_HMAC_SECRET, `${challengeId}\n${email}\n${code}`);
  await sql`INSERT INTO otp_challenges(id, email, code_hmac, expires_at)
    VALUES (${challengeId}, ${email}, ${digest}, ${expiresAt})`;

  const sender = parseSender(env.MAIL_FROM_EMAIL, env.MAIL_FROM_NAME || "KeeyX");
  if (!sender.email) {
    await sql`UPDATE otp_challenges SET consumed_at = now() WHERE id = ${challengeId}`;
    return json({ error: "mail_sender_not_configured" }, 503);
  }
  const sent = await fetch("https://api.brevo.com/v3/smtp/email", {
    method: "POST",
    headers: { "api-key": env.BREVO_API_KEY, "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({
      sender,
      to: [{ email }],
      subject: "Kode masuk KeeyX",
      textContent: `Kode verifikasi KeeyX kamu: ${code}. Kode berlaku beberapa menit dan hanya dapat digunakan sekali.`,
      htmlContent: `<p>Kode verifikasi KeeyX kamu:</p><h2 style="letter-spacing:6px">${code}</h2><p>Kode berlaku beberapa menit dan hanya dapat digunakan sekali. Jangan bagikan kode ini kepada siapa pun.</p>`
    }),
    redirect: "error"
  });
  if (!sent.ok) {
    await sql`UPDATE otp_challenges SET consumed_at = now() WHERE id = ${challengeId}`;
    return json({ error: "email_delivery_failed" }, 502);
  }
  return json({ challenge_id: challengeId, expires_at: expiresAt }, 200);
}

async function otpVerify(request, env, sql) {
  if (!env.OTP_HMAC_SECRET || new TextEncoder().encode(env.OTP_HMAC_SECRET).length < 32) {
    return json({ error: "email_otp_not_configured" }, 503);
  }
  const input = await readJson(request);
  const challengeId = typeof input.challenge_id === "string" ? input.challenge_id : "";
  const code = typeof input.code === "string" ? input.code : "";
  if (!/^[0-9a-f-]{36}$/i.test(challengeId) || !/^\d{6,8}$/.test(code)) {
    return json({ error: "invalid_otp" }, 400);
  }
  const rows = await sql`UPDATE otp_challenges SET attempts = attempts + 1
    WHERE id = ${challengeId} AND consumed_at IS NULL AND expires_at > ${epoch()} AND attempts < 5
    RETURNING email, code_hmac`;
  if (!rows.length) return json({ error: "invalid_or_expired_otp" }, 401);
  const expected = await hmacHex(env.OTP_HMAC_SECRET, `${challengeId}\n${rows[0].email}\n${code}`);
  if (!constantTimeEqual(expected, rows[0].code_hmac)) return json({ error: "invalid_or_expired_otp" }, 401);
  const consumed = await sql`UPDATE otp_challenges SET consumed_at = now()
    WHERE id = ${challengeId} AND consumed_at IS NULL RETURNING email`;
  if (!consumed.length) return json({ error: "invalid_or_expired_otp" }, 401);
  const accountRows = await sql`INSERT INTO accounts(email) VALUES (${consumed[0].email})
    ON CONFLICT(email) DO UPDATE SET email = EXCLUDED.email RETURNING id`;
  return json(await issueSession(sql, accountRows[0].id), 200);
}

function parseSender(emailValue, nameValue) {
  let email = typeof emailValue === "string" ? emailValue.trim() : "";
  let name = typeof nameValue === "string" ? nameValue.trim().slice(0, 80) : "KeeyX";
  if (!email && typeof nameValue === "string") {
    // MAIL_FROM_NAME is intentionally not parsed as an address; MAIL_FROM_EMAIL is required.
    email = "";
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return { email: "", name };
  return { email, name: name || "KeeyX" };
}

async function readJson(request) {
  const length = Number(request.headers.get("content-length") || 0);
  if (length > MAX_BODY_BYTES) throw new Error("request_body_too_large");
  const raw = await request.text();
  if (raw.length > MAX_BODY_BYTES) throw new Error("request_body_too_large");
  if (!raw) return {};
  let value;
  try { value = JSON.parse(raw); } catch { throw new Error("invalid_json_body"); }
  if (!value || typeof value !== "object" || Array.isArray(value)) throw new Error("invalid_json_body");
  return value;
}

function bearerToken(request) {
  const value = request.headers.get("authorization") || "";
  const match = value.match(/^Bearer\s+(.+)$/i);
  return match ? match[1].trim() : null;
}

function randomToken() {
  const bytes = new Uint8Array(32);
  crypto.getRandomValues(bytes);
  return base64Url(bytes);
}

function randomInt(min, max) {
  const range = max - min + 1;
  const ceiling = Math.floor(0x100000000 / range) * range;
  const data = new Uint32Array(1);
  let value;
  do { crypto.getRandomValues(data); value = data[0]; } while (value >= ceiling);
  return min + (value % range);
}

function base64Url(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

async function shaHex(value) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return toHex(new Uint8Array(digest));
}

async function hmacHex(secret, value) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const digest = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(value));
  return toHex(new Uint8Array(digest));
}

function toHex(bytes) {
  return Array.from(bytes, byte => byte.toString(16).padStart(2, "0")).join("");
}

function constantTimeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let difference = 0;
  for (let i = 0; i < a.length; i++) difference |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return difference === 0;
}

function epoch() {
  return Math.floor(Date.now() / 1000);
}

function json(value, status = 200) {
  return new Response(JSON.stringify(value), {
    status,
    headers: {
      ...corsHeaders(),
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      "Referrer-Policy": "no-referrer"
    }
  });
}

function corsHeaders() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    "Access-Control-Max-Age": "86400"
  };
}
