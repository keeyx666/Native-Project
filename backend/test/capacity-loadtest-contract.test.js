import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const root = new URL('../../', import.meta.url);
const loadTestUrl = new URL('backend/ops/capacity-loadtest.mjs', root);
const loadTest = await readFile(loadTestUrl, 'utf8');
const workflow = await readFile(new URL('.github/workflows/backend-capacity-staging.yml', root), 'utf8');

test('capacity load test passes Node syntax validation', () => {
  const result = spawnSync(process.execPath, ['--check', fileURLToPath(loadTestUrl)], { encoding: 'utf8' });
  assert.equal(result.status, 0, result.stderr || 'capacity load test has a syntax error');
});

test('capacity load test is fenced to a local disposable database and local API', () => {
  assert.match(loadTest, /allowedHosts = new Set\(\['localhost', '127\.0\.0\.1', '::1'\]\)/);
  assert.match(loadTest, /keeyx_capacity_test/);
  assert.match(loadTest, /remote databases are blocked/);
  assert.match(loadTest, /production and remote hosts are blocked/);
});

test('capacity workload seeds 10,000 accounts separately from active virtual users', () => {
  assert.match(loadTest, /readArg\('--accounts', '10000'\)/);
  assert.match(loadTest, /seedSyntheticData\(pool, syntheticAccountCount, maxVus\)/);
  assert.match(loadTest, /const activeIds = ids\.slice\(0, activeCount\)/);
});

test('capacity workload covers online live sync and mixed backend routes', () => {
  assert.match(loadTest, /\/v1\/online\/live\//);
  assert.match(loadTest, /\/v1\/chat\/messages/);
  assert.match(loadTest, /\/v1\/cloud\/saves/);
  assert.match(loadTest, /\/v1\/cloud\/usage/);
  assert.match(loadTest, /\/v1\/online\/all-rank/);
  assert.match(loadTest, /\/v1\/online\/queue/);
  assert.match(loadTest, /apiPoolMaxPerProcess/);
  assert.match(loadTest, /perRoute/);
  assert.match(loadTest, /chat_read/);
  assert.match(loadTest, /leaderboard/);
});

test('capacity workflow is scoped to the active branch and isolated PostgreSQL 16', () => {
  assert.match(workflow, /workflow_dispatch:/);
  assert.match(workflow, /push:/);
  assert.match(workflow, /- KeeyX-Resend-OTP/);
  assert.match(workflow, /backend\/src\/\*\*/);
  assert.match(workflow, /backend\/migrations\/\*\*/);
  assert.match(workflow, /postgres:16/);
  assert.match(workflow, /keeyx_capacity_test/);
  assert.match(workflow, /PG_POOL_MAX: "10"/);
  assert.match(workflow, /inputs\.max_vus \|\| '1000'/);
  assert.doesNotMatch(workflow, /secrets\./);
  assert.doesNotMatch(workflow, /^\s*- main\s*$/m);
});
