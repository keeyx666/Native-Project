import pg from 'pg';
import { createHash, randomBytes, randomUUID, createPrivateKey } from 'node:crypto';
import { readFile, writeFile } from 'node:fs/promises';
import os from 'node:os';
import { gzipSync } from 'node:zlib';
import { signXsaveEnvelope } from '../src/xsave-signature.mjs';
import { evaluateCapacityGates } from '../src/capacity-gates.mjs';

const baseUrl = (process.env.BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const databaseUrl = process.env.DATABASE_URL || '';
const smtpSinkUrl = (process.env.CAPACITY_SMTP_SINK_URL || 'http://127.0.0.1:2526').replace(/\/+$/, '');
const signingKeyPath = process.env.XSAVE_ED25519_PRIVATE_KEY_PATH || '';
const outputPath = process.env.CAPACITY_EXTENDED_REPORT_PATH || 'capacity-extended-results.json';
const maxVus = Number(readArg('--max-vus', '1000'));
const stages = [100, 300, 500, 1000].filter((value) => value <= maxVus);
const timeoutMs = 20000;
const allowedHosts = new Set(['localhost', '127.0.0.1', '::1']);
const maxP95Ms = 3000;
const maxErrorPercent = 0.5;

function readArg(name, fallback) {
  const prefix = name + '=';
  const found = process.argv.find((item) => item.startsWith(prefix));
  return found ? found.slice(prefix.length) : fallback;
}

function assertIsolatedTarget() {
  let api;
  let database;
  let mailInspector;
  try {
    api = new URL(baseUrl);
    database = new URL(databaseUrl);
    mailInspector = new URL(smtpSinkUrl);
  } catch {
    throw new Error('BASE_URL, DATABASE_URL and CAPACITY_SMTP_SINK_URL must be valid URLs.');
  }
  if (!allowedHosts.has(api.hostname) || !allowedHosts.has(mailInspector.hostname)) {
    throw new Error('Safety stop: API and SMTP inspector must be localhost; remote hosts are blocked.');
  }
  if (!allowedHosts.has(database.hostname)) {
    throw new Error('Safety stop: DATABASE_URL must point to localhost; remote databases are blocked.');
  }
  if (database.pathname.replace(/^\/+/, '') !== 'keeyx_capacity_test') {
    throw new Error('Safety stop: database name must be keeyx_capacity_test.');
  }
  if (!['http:', 'https:'].includes(api.protocol) || !['http:', 'https:'].includes(mailInspector.protocol)) {
    throw new Error('API and SMTP inspector URLs must use HTTP or HTTPS.');
  }
  if (!signingKeyPath) throw new Error('XSAVE_ED25519_PRIVATE_KEY_PATH is required for valid signed Xsave staging data.');
  if (!Number.isInteger(maxVus) || ![100, 300, 500, 1000].includes(maxVus)) {
    throw new Error('--max-vus must be one of 100, 300, 500, or 1000.');
  }
}

function sha(value) {
  return createHash('sha256').update(value).digest('hex');
}

function percentile(values, p) {
  if (!values.length) return null;
  const sorted = [...values].sort((a, b) => a - b);
  return Number(sorted[Math.max(0, Math.ceil(p * sorted.length) - 1)].toFixed(1));
}

function summarize(values) {
  return {
    p50: percentile(values, 0.50),
    p95: percentile(values, 0.95),
    p99: percentile(values, 0.99),
    max: values.length ? Number(Math.max(...values).toFixed(1)) : null
  };
}

function parseServerTiming(header) {
  const timings = {};
  for (const entry of String(header || '').split(',')) {
    const match = entry.trim().match(/^([a-z][a-z0-9_-]*);dur=([0-9]+(?:\\.[0-9]+)?)$/i);
    if (match) timings[match[1]] = Number(match[2]);
  }
  return timings;
}

function makeMetrics() {
  return { requests: 0, failures: 0, latencies: [], statusCounts: {}, routes: {}, errorSamples: [] };
}

function record(metrics, name, elapsed, status, ok, detail = null, serverTimings = {}) {
  metrics.requests += 1;
  metrics.latencies.push(elapsed);
  const key = String(status);
  metrics.statusCounts[key] = (metrics.statusCounts[key] || 0) + 1;
  const route = metrics.routes[name] || (metrics.routes[name] = {
    requests: 0, failures: 0, latencies: [], statusCounts: {}, serverTimings: {}
  });
  for (const [phase, duration] of Object.entries(serverTimings)) {
    if (Number.isFinite(duration)) (route.serverTimings[phase] ||= []).push(duration);
  }
  route.requests += 1;
  route.latencies.push(elapsed);
  route.statusCounts[key] = (route.statusCounts[key] || 0) + 1;
  if (!ok) {
    metrics.failures += 1;
    route.failures += 1;
    if (metrics.errorSamples.length < 20) metrics.errorSamples.push({ route: name, status, detail });
  }
}

function summarizeMetrics(metrics, elapsedMs) {
  const seconds = Math.max(0.001, elapsedMs / 1000);
  const errorRatePercent = metrics.requests
    ? Number((metrics.failures / metrics.requests * 100).toFixed(3)) : 100;
  const perRoute = Object.fromEntries(Object.entries(metrics.routes).map(([name, value]) => [
    name,
    {
      requests: value.requests,
      failures: value.failures,
      errorRatePercent: value.requests ? Number((value.failures / value.requests * 100).toFixed(3)) : 100,
      latencyMs: summarize(value.latencies),
      serverTimingMs: Object.fromEntries(Object.entries(value.serverTimings).map(([phase, values]) => [
        phase, summarize(values)
      ])),
      statusCounts: value.statusCounts
    }
  ]));
  const latencyMs = summarize(metrics.latencies);
  const capacityGate = evaluateCapacityGates({
    overallP95Ms: latencyMs.p95,
    routeP95Ms: Object.fromEntries(Object.entries(perRoute).map(([name, value]) => [name, value.latencyMs.p95])),
    errorRatePercent,
    routeErrorRatePercent: Object.fromEntries(Object.entries(perRoute).map(([name, value]) => [name, value.errorRatePercent])),
    maxP95Ms,
    maxErrorRatePercent: maxErrorPercent
  });
  return {
    requests: metrics.requests,
    requestsPerSecond: Number((metrics.requests / seconds).toFixed(2)),
    durationSeconds: Number(seconds.toFixed(2)),
    failures: metrics.failures,
    errorRatePercent,
    statusCounts: metrics.statusCounts,
    latencyMs,
    perRoute,
    capacityGate,
    pass: capacityGate.pass,
    ...(metrics.errorSamples.length ? { errorSamples: metrics.errorSamples } : {})
  };
}

async function seedAuthenticatedUsers(pool, count) {
  const users = Array.from({ length: count }, () => {
    const id = randomUUID();
    const accessToken = randomBytes(32).toString('base64url');
    const refreshToken = randomBytes(32).toString('base64url');
    return {
      id,
      email: 'capacity-cloud-' + id + '@example.invalid',
      accessToken,
      accessHash: sha(accessToken),
      refreshHash: sha(refreshToken)
    };
  });
  const expiresAt = Math.floor(Date.now() / 1000) + 3600;
  await pool.query(
    'INSERT INTO accounts(id,email) SELECT x.account_id,x.email FROM unnest($1::uuid[],$2::text[]) AS x(account_id,email)',
    [users.map((user) => user.id), users.map((user) => user.email)]
  );
  await pool.query(
    'INSERT INTO sessions(account_id,access_hash,refresh_hash,access_expires_at,refresh_expires_at) SELECT x.account_id,x.access_hash,x.refresh_hash,$3,$4 FROM unnest($1::uuid[],$2::text[],$5::text[]) AS x(account_id,access_hash,refresh_hash)',
    [users.map((user) => user.id), users.map((user) => user.accessHash), expiresAt, expiresAt + 30 * 86400, users.map((user) => user.refreshHash)]
  );
  return users;
}

async function makeSignedPayload(privateKey) {
  const rows = Array.from({ length: 256 }, (_, index) => [index, randomBytes(128).toString('hex')]);
  const envelope = {
    format: 'keeyx-career-save',
    schema: 1,
    career: {
      manager: 'KeeyX Isolated Capacity Test',
      sourceSave: {
        format: '73ml-save',
        schema: 6,
        tables: {
          squads: { cols: ['id', 'state'], rows },
          meta: { cols: ['key', 'value'], rows: [['mode', 'capacity-test'], ['season', 1]] }
        }
      }
    }
  };
  const signed = signXsaveEnvelope(envelope, { privateKey, keyId: 'keeyx-capacity-stage' });
  return gzipSync(Buffer.from(JSON.stringify(signed), 'utf8'), { level: 6 });
}

async function runCloudStage(users, vus, payload, expectedSha256, userOffset = 0) {
  const metrics = makeMetrics();
  const startedAt = performance.now();
  const stageUsers = users.slice(userOffset, userOffset + vus);
  if (stageUsers.length !== vus) throw new Error('cloud_save_stage_user_pool_too_small');
  const workers = stageUsers.map(async (user) => {
    const path = '/v1/cloud/saves/capacity-roundtrip';
    const headers = {
      authorization: 'Bearer ' + user.accessToken,
      accept: 'application/json',
      'content-type': 'application/gzip',
      'x-keeyx-expected-revision': '0',
      'cache-control': 'no-cache'
    };

    let putStarted = performance.now();
    try {
      const response = await fetch(baseUrl + path, {
        method: 'PUT',
        headers,
        body: payload,
        signal: AbortSignal.timeout(timeoutMs)
      });
      const elapsed = performance.now() - putStarted;
      const body = await response.json().catch(() => ({}));
      const ok = response.status === 200 && body.saved === true && Number(body.revision) === 1
        && body.sha256 === expectedSha256;
      record(metrics, 'cloud_upload', elapsed, response.status, ok,
        ok ? null : body.error || 'upload_response_mismatch',
        parseServerTiming(response.headers.get('server-timing')));
      if (!ok) return;
    } catch (error) {
      record(metrics, 'cloud_upload', performance.now() - putStarted, 'NETWORK', false, error?.name || 'upload_failed');
      return;
    }

    putStarted = performance.now();
    try {
      const response = await fetch(baseUrl + path, {
        method: 'GET',
        headers: { authorization: 'Bearer ' + user.accessToken, accept: 'application/gzip', 'cache-control': 'no-cache' },
        signal: AbortSignal.timeout(timeoutMs)
      });
      const downloaded = Buffer.from(await response.arrayBuffer());
      const digestHeader = response.headers.get('x-keeyx-sha256');
      const ok = response.status === 200 && downloaded.length === payload.length
        && sha(downloaded) === expectedSha256 && digestHeader === expectedSha256;
      record(metrics, 'cloud_download', performance.now() - putStarted, response.status, ok,
        ok ? null : 'download_payload_or_digest_mismatch');
    } catch (error) {
      record(metrics, 'cloud_download', performance.now() - putStarted, 'NETWORK', false, error?.name || 'download_failed');
    }
  });
  await Promise.all(workers);
  return summarizeMetrics(metrics, performance.now() - startedAt);
}

async function runCloudSaveConcurrency(user, payload, expectedSha256, attempts = 24) {
  const slot = 'capacity-conflict-check';
  const path = baseUrl + '/v1/cloud/saves/' + slot;
  const started = performance.now();
  const outcomes = await Promise.all(Array.from({ length: attempts }, async () => {
    const requestStarted = performance.now();
    try {
      const response = await fetch(path, {
        method: 'PUT',
        headers: {
          authorization: 'Bearer ' + user.accessToken,
          accept: 'application/json',
          'content-type': 'application/gzip',
          'x-keeyx-expected-revision': '0',
          'cache-control': 'no-cache'
        },
        body: payload,
        signal: AbortSignal.timeout(timeoutMs)
      });
      const body = await response.json().catch(() => ({}));
      return {
        status: response.status,
        body,
        latencyMs: performance.now() - requestStarted
      };
    } catch (error) {
      return {
        status: 'NETWORK',
        body: { error: error?.name || 'upload_failed' },
        latencyMs: performance.now() - requestStarted
      };
    }
  }));

  const winners = outcomes.filter(item => item.status === 200
    && item.body.saved === true && Number(item.body.revision) === 1
    && item.body.sha256 === expectedSha256);
  const conflicts = outcomes.filter(item => item.status === 409
    && item.body.error === 'cloud_save_revision_conflict'
    && Number(item.body.current_revision) === 1);
  const unexpected = outcomes.filter(item => !winners.includes(item) && !conflicts.includes(item));
  const historyResponse = await fetch(path + '/revisions', {
    headers: { authorization: 'Bearer ' + user.accessToken, accept: 'application/json', 'cache-control': 'no-cache' },
    signal: AbortSignal.timeout(timeoutMs)
  });
  const history = await historyResponse.json().catch(() => ({}));
  const downloadResponse = await fetch(path, {
    headers: { authorization: 'Bearer ' + user.accessToken, accept: 'application/gzip', 'cache-control': 'no-cache' },
    signal: AbortSignal.timeout(timeoutMs)
  });
  const downloaded = Buffer.from(await downloadResponse.arrayBuffer());
  const digestMatches = downloadResponse.status === 200
    && downloaded.length === payload.length
    && sha(downloaded) === expectedSha256
    && downloadResponse.headers.get('x-keeyx-sha256') === expectedSha256;
  const pass = winners.length === 1
    && conflicts.length === attempts - 1
    && unexpected.length === 0
    && historyResponse.status === 200
    && Array.isArray(history.revisions)
    && history.revisions.length === 1
    && Number(history.revisions[0]?.revision) === 1
    && history.has_more === false
    && digestMatches;
  return {
    attempts,
    successes: winners.length,
    expectedConflicts: conflicts.length,
    unexpectedResponses: unexpected.map(item => ({
      status: item.status,
      error: item.body?.error || null,
      currentRevision: item.body?.current_revision ?? null
    })),
    latencyMs: summarize(outcomes.map(item => item.latencyMs)),
    historyRevisionCount: history.revisions?.length ?? null,
    latestRevision: Number(history.revisions?.[0]?.revision || 0),
    downloadDigestMatches: digestMatches,
    durationMs: Number((performance.now() - started).toFixed(1)),
    pass
  };
}

async function runLegacyCloudSaveHeadSync(pool, user, payload, expectedSha256) {
  const slot = 'capacity-legacy-sync';
  await pool.query(
    `INSERT INTO cloud_career_saves(account_id,slot_id,revision,payload,payload_sha256,payload_bytes)
     VALUES($1,$2,7,$3,$4,$5)`,
    [user.id, slot, payload, expectedSha256, payload.length]
  );
  const head = await pool.query(
    'SELECT revision FROM cloud_career_save_heads WHERE account_id=$1 AND slot_id=$2',
    [user.id, slot]
  );
  const triggerAdvancedHead = Number(head.rows[0]?.revision || 0) === 7;
  const path = baseUrl + '/v1/cloud/saves/' + slot;
  const response = await fetch(path, {
    method: 'PUT',
    headers: {
      authorization: 'Bearer ' + user.accessToken,
      accept: 'application/json',
      'content-type': 'application/gzip',
      'x-keeyx-expected-revision': '7',
      'cache-control': 'no-cache'
    },
    body: payload,
    signal: AbortSignal.timeout(timeoutMs)
  });
  const body = await response.json().catch(() => ({}));
  const historyResponse = await fetch(path + '/revisions', {
    headers: { authorization: 'Bearer ' + user.accessToken, accept: 'application/json', 'cache-control': 'no-cache' },
    signal: AbortSignal.timeout(timeoutMs)
  });
  const history = await historyResponse.json().catch(() => ({}));
  const downloadResponse = await fetch(path, {
    headers: { authorization: 'Bearer ' + user.accessToken, accept: 'application/gzip', 'cache-control': 'no-cache' },
    signal: AbortSignal.timeout(timeoutMs)
  });
  const downloaded = Buffer.from(await downloadResponse.arrayBuffer());
  const digestMatches = downloadResponse.status === 200
    && downloaded.length === payload.length
    && sha(downloaded) === expectedSha256
    && downloadResponse.headers.get('x-keeyx-sha256') === expectedSha256;
  const revisions = Array.isArray(history.revisions)
    ? history.revisions.map(item => Number(item.revision)) : [];
  const pass = triggerAdvancedHead
    && response.status === 200
    && body.saved === true
    && Number(body.revision) === 8
    && historyResponse.status === 200
    && revisions.length === 2
    && revisions[0] === 8
    && revisions[1] === 7
    && history.has_more === false
    && digestMatches;
  return {
    seededLegacyRevision: 7,
    triggerAdvancedHead,
    uploadStatus: response.status,
    newRevision: Number(body.revision || 0),
    historyRevisions: revisions,
    downloadDigestMatches: digestMatches,
    pass
  };
}



async function runCloudSaveHeadMigrationBackfill(pool, user, payload, expectedSha256) {
  const slot = 'capacity-migration-backfill';
  const migration051 = await readFile(new URL('../migrations/051_cloud_career_save_heads.sql', import.meta.url), 'utf8');
  const migration052 = await readFile(new URL('../migrations/052_cloud_career_save_head_sync.sql', import.meta.url), 'utf8');
  const migration053 = await readFile(new URL('../migrations/053_cloud_career_save_head_noop_guard.sql', import.meta.url), 'utf8');
  const client = await pool.connect();
  let committed = false;
  let migration051Revision = 0;

  try {
    await client.query('BEGIN');
    // Recreate the pre-head schema state within one disposable-database transaction.
    // Existing history rows remain while the derived head table and trigger are removed.
    await client.query('DROP TRIGGER IF EXISTS cloud_career_save_head_sync ON cloud_career_saves');
    await client.query('DROP TABLE IF EXISTS cloud_career_save_heads');
    await client.query(
      `INSERT INTO cloud_career_saves(account_id,slot_id,revision,payload,payload_sha256,payload_bytes)
       VALUES($1,$2,2,$3,$4,$5),($1,$2,7,$3,$4,$5),($1,$2,9,$3,$4,$5)`,
      [user.id, slot, payload, expectedSha256, payload.length]
    );

    // Run 051 alone first and inspect its backfill before 052 performs its safety backfill.
    await client.query(migration051);
    const after051 = await client.query(
      'SELECT revision FROM cloud_career_save_heads WHERE account_id=$1 AND slot_id=$2',
      [user.id, slot]
    );
    migration051Revision = Number(after051.rows[0]?.revision || 0);

    await client.query(migration052);
    await client.query(migration053);
    await client.query('COMMIT');
    committed = true;
  } finally {
    if (!committed) await client.query('ROLLBACK').catch(() => {});
    client.release();
  }

  const history = await pool.query(
    'SELECT revision FROM cloud_career_saves WHERE account_id=$1 AND slot_id=$2 ORDER BY revision DESC',
    [user.id, slot]
  );
  const headAfterMigration = await pool.query(
    'SELECT revision FROM cloud_career_save_heads WHERE account_id=$1 AND slot_id=$2',
    [user.id, slot]
  );

  // Confirm the reinstalled legacy INSERT trigger still advances the reconstructed head.
  await pool.query(
    `INSERT INTO cloud_career_saves(account_id,slot_id,revision,payload,payload_sha256,payload_bytes)
     VALUES($1,$2,10,$3,$4,$5)`,
    [user.id, slot, payload, expectedSha256, payload.length]
  );
  const headAfterLegacyInsert = await pool.query(
    'SELECT revision FROM cloud_career_save_heads WHERE account_id=$1 AND slot_id=$2',
    [user.id, slot]
  );
  const historyRevisions = history.rows.map(row => Number(row.revision));
  const migrationRevision = Number(headAfterMigration.rows[0]?.revision || 0);
  const triggerRevision = Number(headAfterLegacyInsert.rows[0]?.revision || 0);

  return {
    migration051BackfilledRevision: migration051Revision,
    migration052FinalHeadRevision: migrationRevision,
    historicalRevisions: historyRevisions,
    headAfterLegacyInsert: triggerRevision,
    pass: migration051Revision === 9
      && migrationRevision === 9
      && historyRevisions.length === 3
      && historyRevisions[0] === 9
      && historyRevisions[1] === 7
      && historyRevisions[2] === 2
      && triggerRevision === 10
  };
}

async function runMixedCloudSaveWriterCompatibility(pool, user, payload, expectedSha256) {
  const key = user.id;
  const oldFirstSlot = 'capacity-old-writer-first';
  const newFirstSlot = 'capacity-new-writer-first';

  async function upload(slot, expectedRevision) {
    const response = await fetch(baseUrl + '/v1/cloud/saves/' + slot, {
      method: 'PUT',
      headers: {
        authorization: 'Bearer ' + user.accessToken,
        accept: 'application/json',
        'content-type': 'application/gzip',
        'x-keeyx-expected-revision': String(expectedRevision),
        'cache-control': 'no-cache'
      },
      body: payload,
      signal: AbortSignal.timeout(timeoutMs)
    });
    return { status: response.status, body: await response.json().catch(() => ({})) };
  }

  async function slotState(slot) {
    const [head, history] = await Promise.all([
      pool.query(
        'SELECT revision FROM cloud_career_save_heads WHERE account_id=$1 AND slot_id=$2',
        [user.id, slot]
      ),
      pool.query(
        'SELECT revision FROM cloud_career_saves WHERE account_id=$1 AND slot_id=$2 ORDER BY revision DESC',
        [user.id, slot]
      )
    ]);
    return {
      headRevision: Number(head.rows[0]?.revision || 0),
      historyRevisions: history.rows.map(row => Number(row.revision))
    };
  }

  async function waitForApiAdvisoryWait() {
    const deadline = Date.now() + 5000;
    while (Date.now() < deadline) {
      const result = await pool.query(`
        SELECT EXISTS (
          SELECT 1
          FROM pg_stat_activity
          WHERE datname=current_database()
            AND wait_event_type='Lock'
            AND wait_event='advisory'
            AND regexp_replace(query, '^[[:space:]]+', '') LIKE 'WITH slot_lock AS MATERIALIZED%'
        ) AS waiting
      `);
      if (result.rows[0]?.waiting) return true;
      await new Promise(resolve => setTimeout(resolve, 25));
    }
    return false;
  }

  // Old-version writer acquires the original transaction lock and reads MAX(revision).
  // The new API writer is then made to wait on that exact lock before the old writer commits.
  const oldClient = await pool.connect();
  let oldCommitted = false;
  let blockedApiPromise = null;
  let oldFirst;
  try {
    await oldClient.query('BEGIN');
    await oldClient.query(
      'SELECT pg_advisory_xact_lock(hashtextextended($1,0))',
      [key + ':' + oldFirstSlot]
    );
    const latest = await oldClient.query(
      'SELECT COALESCE(MAX(revision),0)::bigint AS revision FROM cloud_career_saves WHERE account_id=$1 AND slot_id=$2',
      [user.id, oldFirstSlot]
    );
    const oldCurrent = Number(latest.rows[0]?.revision || 0);
    if (oldCurrent !== 0) throw new Error('mixed_writer_old_first_slot_not_empty');

    blockedApiPromise = upload(oldFirstSlot, 0).catch(error => ({
      status: 'NETWORK',
      body: { error: error?.name || 'mixed_writer_api_failed' }
    }));
    const apiWaited = await waitForApiAdvisoryWait();
    if (!apiWaited) throw new Error('new_writer_did_not_wait_for_legacy_advisory_lock');

    await oldClient.query(
      `INSERT INTO cloud_career_saves(account_id,slot_id,revision,payload,payload_sha256,payload_bytes)
       VALUES($1,$2,1,$3,$4,$5)`,
      [user.id, oldFirstSlot, payload, expectedSha256, payload.length]
    );
    await oldClient.query('COMMIT');
    oldCommitted = true;

    const apiResult = await blockedApiPromise;
    const state = await slotState(oldFirstSlot);
    oldFirst = {
      legacyCommitRevision: 1,
      apiStatus: apiResult.status,
      apiError: apiResult.body?.error || null,
      apiCurrentRevision: Number(apiResult.body?.current_revision || 0),
      ...state,
      pass: apiResult.status === 409
        && apiResult.body?.error === 'cloud_save_revision_conflict'
        && Number(apiResult.body?.current_revision) === 1
        && state.headRevision === 1
        && state.historyRevisions.length === 1
        && state.historyRevisions[0] === 1
    };
  } finally {
    if (!oldCommitted) await oldClient.query('ROLLBACK').catch(() => {});
    oldClient.release();
  }

  // Reverse order: the new writer creates revision 1, then the old transaction writer
  // must observe it under the same advisory lock and append revision 2 without divergence.
  const newResult = await upload(newFirstSlot, 0);
  const newClient = await pool.connect();
  let newFirstLegacyCommitted = false;
  let newFirstLegacyRevision = 0;
  try {
    await newClient.query('BEGIN');
    await newClient.query(
      'SELECT pg_advisory_xact_lock(hashtextextended($1,0))',
      [key + ':' + newFirstSlot]
    );
    const latest = await newClient.query(
      'SELECT COALESCE(MAX(revision),0)::bigint AS revision FROM cloud_career_saves WHERE account_id=$1 AND slot_id=$2',
      [user.id, newFirstSlot]
    );
    const oldCurrent = Number(latest.rows[0]?.revision || 0);
    if (oldCurrent !== 1) throw new Error('legacy_writer_did_not_observe_new_revision');
    newFirstLegacyRevision = oldCurrent + 1;
    await newClient.query(
      `INSERT INTO cloud_career_saves(account_id,slot_id,revision,payload,payload_sha256,payload_bytes)
       VALUES($1,$2,$3,$4,$5,$6)`,
      [user.id, newFirstSlot, newFirstLegacyRevision, payload, expectedSha256, payload.length]
    );
    await newClient.query('COMMIT');
    newFirstLegacyCommitted = true;
  } finally {
    if (!newFirstLegacyCommitted) await newClient.query('ROLLBACK').catch(() => {});
    newClient.release();
  }

  const reverseState = await slotState(newFirstSlot);
  const newFirst = {
    apiStatus: newResult.status,
    apiRevision: Number(newResult.body?.revision || 0),
    legacyObservedRevision: 1,
    legacyCommittedRevision: newFirstLegacyRevision,
    ...reverseState,
    pass: newResult.status === 200
      && newResult.body?.saved === true
      && Number(newResult.body?.revision) === 1
      && newFirstLegacyRevision === 2
      && reverseState.headRevision === 2
      && reverseState.historyRevisions.length === 2
      && reverseState.historyRevisions[0] === 2
      && reverseState.historyRevisions[1] === 1
  };

  return {
    oldWriterWinsWhileNewWriterWaits: oldFirst,
    newWriterThenLegacyWriter: newFirst,
    pass: oldFirst.pass && newFirst.pass
  };
}

async function readDeliveredCode(email) {
  const deadline = Date.now() + 10000;
  while (Date.now() < deadline) {
    const response = await fetch(smtpSinkUrl + '/code?email=' + encodeURIComponent(email), {
      signal: AbortSignal.timeout(2000),
      headers: { 'cache-control': 'no-cache' }
    }).catch(() => null);
    if (response?.ok) {
      const result = await response.json().catch(() => ({}));
      if (/^\d{6}$/.test(result.code || '')) return result.code;
    }
    await new Promise((resolve) => setTimeout(resolve, 50));
  }
  return null;
}

async function runOtpStage(users, vus) {
  const metrics = makeMetrics();
  const deliveryLatencies = [];
  const flowLatencies = [];
  const startedAt = performance.now();

  await Promise.all(users.slice(0, vus).map(async (user) => {
    const email = 'capacity-otp-' + vus + '-' + user.id + '@example.invalid';
    const flowStarted = performance.now();
    let response;
    let result = {};
    let requestStarted = performance.now();
    try {
      response = await fetch(baseUrl + '/v1/auth/email/otp/request', {
        method: 'POST',
        headers: { 'content-type': 'application/json', accept: 'application/json' },
        body: JSON.stringify({ email }),
        signal: AbortSignal.timeout(timeoutMs)
      });
      result = await response.json().catch(() => ({}));
      const ok = response.status === 200 && typeof result.challenge_id === 'string';
      record(metrics, 'otp_request', performance.now() - requestStarted, response.status, ok,
        ok ? null : result.error || 'otp_request_rejected');
      if (!ok) return;
    } catch (error) {
      record(metrics, 'otp_request', performance.now() - requestStarted, 'NETWORK', false, error?.name || 'otp_request_failed');
      return;
    }

    const deliveryStarted = performance.now();
    const code = await readDeliveredCode(email);
    const deliveryElapsed = performance.now() - deliveryStarted;
    deliveryLatencies.push(deliveryElapsed);
    if (!code) {
      record(metrics, 'smtp_delivery', deliveryElapsed, 'NOT_DELIVERED', false, 'local_smtp_sink_did_not_capture_otp');
      return;
    }
    record(metrics, 'smtp_delivery', deliveryElapsed, 200, true);

    requestStarted = performance.now();
    try {
      response = await fetch(baseUrl + '/v1/auth/email/otp/verify', {
        method: 'POST',
        headers: { 'content-type': 'application/json', accept: 'application/json' },
        body: JSON.stringify({ challenge_id: result.challenge_id, code }),
        signal: AbortSignal.timeout(timeoutMs)
      });
      const grant = await response.json().catch(() => ({}));
      const ok = response.status === 200 && typeof grant.access_token === 'string'
        && typeof grant.refresh_token === 'string';
      record(metrics, 'otp_verify', performance.now() - requestStarted, response.status, ok,
        ok ? null : grant.error || 'otp_verify_rejected');
    } catch (error) {
      record(metrics, 'otp_verify', performance.now() - requestStarted, 'NETWORK', false, error?.name || 'otp_verify_failed');
    } finally {
      flowLatencies.push(performance.now() - flowStarted);
    }
  }));

  const summary = summarizeMetrics(metrics, performance.now() - startedAt);
  summary.mailDeliveryLatencyMs = summarize(deliveryLatencies);
  summary.fullOtpFlowLatencyMs = summarize(flowLatencies);
  const perRoute = summary.perRoute;
  const capacityGate = evaluateCapacityGates({
    overallP95Ms: summary.latencyMs.p95,
    routeP95Ms: Object.fromEntries(Object.entries(perRoute).map(([name, value]) => [name, value.latencyMs.p95])),
    additionalP95Ms: { full_otp_flow: summary.fullOtpFlowLatencyMs.p95 },
    errorRatePercent: summary.errorRatePercent,
    routeErrorRatePercent: Object.fromEntries(Object.entries(perRoute).map(([name, value]) => [name, value.errorRatePercent])),
    maxP95Ms,
    maxErrorRatePercent: maxErrorPercent
  });
  summary.capacityGate = capacityGate;
  summary.pass = capacityGate.pass;
  return summary;
}

async function main() {
  assertIsolatedTarget();
  const privateKeyPem = await readFile(signingKeyPath, 'utf8');
  const privateKey = createPrivateKey(privateKeyPem);
  const smtpHealth = await fetch(smtpSinkUrl + '/healthz', { signal: AbortSignal.timeout(3000) });
  if (!smtpHealth.ok) throw new Error('Local SMTP test sink is not healthy.');
  const pool = new pg.Pool({ connectionString: databaseUrl, max: 3, connectionTimeoutMillis: 5000 });
  const report = {
    generatedAt: new Date().toISOString(),
    target: baseUrl,
    database: 'keeyx_capacity_test',
    runner: {
      platform: process.platform,
      architecture: process.arch,
      cpuCount: os.cpus().length,
      totalMemoryBytes: os.totalmem()
    },
    syntheticActiveUsers: maxVus,
    seededData: {},
    thresholds: {
      p95MaxMs: maxP95Ms,
      maxErrorRatePercent: maxErrorPercent,
      note: 'Extended staging gates only; localhost SMTP sink and disposable PostgreSQL do not represent production email delivery or Railway capacity.'
    },
    profiles: { cloud_save_roundtrip: [], cloud_save_concurrency: null, cloud_save_legacy_sync: null, cloud_save_head_backfill: null, cloud_save_mixed_writer: null, otp_email_verify: [] }
  };

  let exitCode = 0;
  try {
    // Each cloud-save stage gets fresh synthetic accounts so expected revision=0
    // remains valid; a reused account would correctly receive HTTP 409 on later stages.
    const cloudSaveStageUserCount = stages.reduce((total, vus) => total + vus, 0);
    const users = await seedAuthenticatedUsers(pool, Math.max(maxVus, cloudSaveStageUserCount));
    const payload = await makeSignedPayload(privateKey);
    const digest = sha(payload);
    report.seededData = {
      authenticatedUsers: users.length,
      cloudSaveStageAccounts: cloudSaveStageUserCount,
      signedCloudSaveBytes: payload.length,
      cloudSaveFormat: 'gzip signed schema-2 Xsave',
      emailMode: 'localhost SMTP sink; no external email provider'
    };

    let cloudUserOffset = 0;
    for (const vus of stages) {
      const result = await runCloudStage(users, vus, payload, digest, cloudUserOffset);
      report.profiles.cloud_save_roundtrip.push({ virtualUsers: vus, ...result });
      console.log(JSON.stringify({ profile: 'cloud_save_roundtrip', virtualUsers: vus, requests: result.requests, failures: result.failures, p95Ms: result.latencyMs.p95, pass: result.pass }));
      cloudUserOffset += vus;
      if (!result.pass) exitCode = 1;
    }

    // Exercise same-account, same-slot uploads with one shared expected revision.
    // Exactly one writer may advance revision 0 -> 1; all other writers must conflict.
    const validationUsers = await seedAuthenticatedUsers(pool, 1);
    const concurrency = await runCloudSaveConcurrency(validationUsers[0], payload, digest);
    report.profiles.cloud_save_concurrency = concurrency;
    console.log(JSON.stringify({
      profile: 'cloud_save_concurrency',
      attempts: concurrency.attempts,
      successes: concurrency.successes,
      expectedConflicts: concurrency.expectedConflicts,
      unexpectedResponses: concurrency.unexpectedResponses.length,
      pass: concurrency.pass
    }));
    if (!concurrency.pass) exitCode = 1;

    // Simulate a legacy writer inserting into history directly. Migration 052's
    // trigger must advance the revision head so the new CAS writer can continue at revision 8.
    const legacySync = await runLegacyCloudSaveHeadSync(pool, validationUsers[0], payload, digest);
    report.profiles.cloud_save_legacy_sync = legacySync;
    console.log(JSON.stringify({ profile: 'cloud_save_legacy_sync', ...legacySync }));
    if (!legacySync.pass) exitCode = 1;

    const headBackfill = await runCloudSaveHeadMigrationBackfill(pool, validationUsers[0], payload, digest);
    report.profiles.cloud_save_head_backfill = headBackfill;
    console.log(JSON.stringify({ profile: 'cloud_save_head_backfill', ...headBackfill }));
    if (!headBackfill.pass) exitCode = 1;

    const mixedWriter = await runMixedCloudSaveWriterCompatibility(pool, validationUsers[0], payload, digest);
    report.profiles.cloud_save_mixed_writer = mixedWriter;
    console.log(JSON.stringify({ profile: 'cloud_save_mixed_writer', ...mixedWriter }));
    if (!mixedWriter.pass) exitCode = 1;

    for (const vus of stages) {
      const result = await runOtpStage(users, vus);
      report.profiles.otp_email_verify.push({ virtualUsers: vus, ...result });
      console.log(JSON.stringify({ profile: 'otp_email_verify', virtualUsers: vus, requests: result.requests, failures: result.failures, p95Ms: result.latencyMs.p95, mailP95Ms: result.mailDeliveryLatencyMs.p95, pass: result.pass }));
      if (!result.pass) exitCode = 1;
    }
  } finally {
    await pool.end();
    report.completedAt = new Date().toISOString();
    await writeFile(outputPath, JSON.stringify(report, null, 2));
    console.log('EXTENDED_CAPACITY_REPORT=' + outputPath);
  }
  return exitCode;
}

main().then((code) => {
  process.exitCode = code;
}).catch(async (error) => {
  console.error('Extended capacity staging test failed:', error?.message || error);
  try {
    await writeFile(outputPath, JSON.stringify({ generatedAt: new Date().toISOString(), failed: true, error: error?.message || String(error) }, null, 2));
  } catch {}
  process.exitCode = 1;
});
