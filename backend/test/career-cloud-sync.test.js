import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
test('career cloud snapshot migration isolates one revisioned snapshot per account', async () => {
  const sql = await readFile(new URL('migrations/031_career_cloud_snapshots.sql', root), 'utf8');
  assert.match(sql, /account_id UUID PRIMARY KEY REFERENCES accounts\(id\) ON DELETE CASCADE/);
  assert.match(sql, /revision BIGINT NOT NULL DEFAULT 1/);
  assert.match(sql, /snapshot JSONB NOT NULL/);
  assert.match(sql, /checksum_sha256/);
});
test('career cloud API requires authenticated account and rejects stale revisions', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const start = source.indexOf('async function careerCloudSync');
  const end = source.indexOf('async function bodyLimited', start);
  const handler = source.slice(start, end);
  assert.ok(source.includes("req.url === '/v1/me/career-sync'"));
  assert.ok(handler.includes('authenticatedAccount(req)'));
  assert.ok(handler.includes('base_revision'));
  assert.ok(handler.includes('FOR UPDATE'));
  assert.ok(handler.includes('revision_conflict'));
  assert.ok(handler.includes('createHash(\'sha256\')'));
  assert.ok(handler.includes('64 * 1024 * 1024'));
});
test('cloud snapshots are account scoped and revision checked under a transaction lock', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const start = source.indexOf('async function careerCloudSync');
  const end = source.indexOf('async function bodyLimited', start);
  const handler = source.slice(start, end);
  assert.ok(handler.includes('pg_advisory_xact_lock'));
  assert.ok(handler.includes('WHERE account_id=$1 FOR UPDATE'));
  assert.ok(handler.includes('WHERE account_id=$1 RETURNING revision,updated_at'));
  assert.ok(handler.includes('COMMIT'));
});
