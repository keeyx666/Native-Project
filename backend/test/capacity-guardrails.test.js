import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
const server = await readFile(new URL('src/server.js', root), 'utf8');
const migrations = await readFile(new URL('src/migrate.js', root), 'utf8');
const livenessMigration = await readFile(new URL('migrations/048_online_queue_liveness.sql', root), 'utf8');

test('queue expiration uses last_seen_at while FIFO remains based on created_at', () => {
  const start = server.indexOf('async function onlineQueueJoin');
  const end = server.indexOf('async function onlineQueuePoll', start);
  const join = server.slice(start, end);
  assert.match(join, /DELETE FROM online_queue WHERE last_seen_at < now\(\) - interval '45 seconds' OR account_id=\$1/);
  assert.match(join, /ORDER BY q\.created_at LIMIT 1 FOR UPDATE SKIP LOCKED/);

  const pollEnd = server.indexOf('async function onlineQueueLeave', end);
  const poll = server.slice(end, pollEnd);
  assert.match(poll, /UPDATE online_queue SET last_seen_at=now\(\)/);
  assert.match(poll, /last_seen_at < now\(\) - interval '10 seconds'/);
  assert.doesNotMatch(poll, /UPDATE online_queue SET created_at/);
  assert.match(livenessMigration, /ADD COLUMN IF NOT EXISTS last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now\(\)/);
  assert.match(livenessMigration, /ON online_queue\(last_seen_at\)/);
  assert.match(migrations, /"048_online_queue_liveness\.sql"/);
});

test('PostgreSQL pool limits are configurable and bounded per process', () => {
  assert.match(server, /max: clampInt\(env\.PG_POOL_MAX, 10, 1, 50\)/);
  assert.match(server, /idleTimeoutMillis: clampInt\(env\.PG_IDLE_TIMEOUT_MS, 30000, 5000, 120000\)/);
  assert.match(server, /connectionTimeoutMillis: clampInt\(env\.PG_CONNECTION_TIMEOUT_MS, 5000, 1000, 30000\)/);
});

test('OTP request cap is serialized across API replicas', () => {
  const start = server.indexOf('async function otpRequest');
  const end = server.indexOf('async function otpVerify', start);
  const handler = server.slice(start, end);
  const lock = handler.indexOf('pg_advisory_xact_lock');
  const count = handler.indexOf('SELECT count(*)::int AS n FROM otp_challenges');
  const insert = handler.indexOf('INSERT INTO otp_challenges(id,email,code_hmac,expires_at)');
  const commit = handler.indexOf("await otpClient.query('COMMIT')");
  assert.ok(lock >= 0 && count > lock && insert > count && commit > insert);
  assert.match(handler, /otp-request:' \+ email/);
  assert.match(handler, /finally\s*\{\s*otpClient\.release\(\)/);
});
