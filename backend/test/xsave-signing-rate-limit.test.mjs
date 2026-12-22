import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const server = fs.readFileSync(new URL('../src/server.js', import.meta.url), 'utf8');
const migration = fs.readFileSync(new URL('../migrations/043_xsave_signing_rate_limits.sql', import.meta.url), 'utf8');
const runner = fs.readFileSync(new URL('../src/migrate.js', import.meta.url), 'utf8');

test('Xsave signing endpoint enforces persistent per-account quotas before reading payload', () => {
  const start = server.indexOf('async function signCareerXsave');
  const end = server.indexOf('async function putCloudCareerSave', start);
  const handler = server.slice(start, end);
  assert.ok(start >= 0 && end > start);
  assert.match(handler, /authenticatedAccount\(req\)/);
  assert.match(handler, /INSERT INTO xsave_signing_rate_limits AS rl/);
  assert.match(handler, /minute_count > 5|minute_count\) > 5/);
  assert.match(handler, /day_count\) > 100/);
  assert.ok(handler.indexOf('xsave_signing_rate_limited') < handler.indexOf('rawBodyLimit(req'));
});

test('Xsave signing quota migration is account-scoped and included in migration chain', () => {
  assert.match(migration, /account_id UUID PRIMARY KEY REFERENCES accounts\(id\) ON DELETE CASCADE/);
  assert.match(migration, /minute_count INTEGER NOT NULL DEFAULT 0/);
  assert.match(migration, /day_count INTEGER NOT NULL DEFAULT 0/);
  assert.match(runner, /043_xsave_signing_rate_limits\.sql/);
});
