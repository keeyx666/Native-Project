import pg from 'pg';
import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { writeFile } from 'node:fs/promises';
import os from 'node:os';
import { evaluateCapacityGates } from '../src/capacity-gates.mjs';

const baseUrl = (process.env.BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const databaseUrl = process.env.DATABASE_URL || '';
const outputPath = process.env.CAPACITY_REPORT_PATH || 'capacity-loadtest-results.json';
const maxVus = Number(readArg('--max-vus', '1000'));
const syntheticAccountCount = Number(readArg('--accounts', '10000'));
const stageSeconds = Number(readArg('--stage-seconds', '20'));
const requestIntervalMs = 1000;
const requestTimeoutMs = 8000;
const p95LimitMs = 1000;
const errorLimitPercent = 0.5;
const allowedHosts = new Set(['localhost', '127.0.0.1', '::1']);

function readArg(name, fallback) {
  const prefix = name + '=';
  const found = process.argv.find((item) => item.startsWith(prefix));
  return found ? found.slice(prefix.length) : fallback;
}

function assertIsolatedTarget() {
  let target;
  let database;
  try {
    target = new URL(baseUrl);
    database = new URL(databaseUrl);
  } catch {
    throw new Error('BASE_URL and DATABASE_URL must be valid URLs.');
  }
  if (!allowedHosts.has(target.hostname)) {
    throw new Error('Safety stop: BASE_URL must point to localhost; production and remote hosts are blocked.');
  }
  if (!allowedHosts.has(database.hostname)) {
    throw new Error('Safety stop: DATABASE_URL must point to localhost; remote databases are blocked.');
  }
  if (database.pathname.replace(/^\/+/, '') !== 'keeyx_capacity_test') {
    throw new Error('Safety stop: database name must be keeyx_capacity_test.');
  }
  if (!['http:', 'https:'].includes(target.protocol)) {
    throw new Error('BASE_URL must use HTTP or HTTPS.');
  }
}

function sha(value) {
  return createHash('sha256').update(value).digest('hex');
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function percentile(values, p) {
  if (!values.length) return null;
  const sorted = [...values].sort((a, b) => a - b);
  return Number(sorted[Math.max(0, Math.ceil(p * sorted.length) - 1)].toFixed(1));
}

function summarizeLatency(values) {
  return {
    p50: percentile(values, 0.50),
    p95: percentile(values, 0.95),
    p99: percentile(values, 0.99),
    max: values.length ? Number(Math.max(...values).toFixed(1)) : null
  };
}

async function databaseSnapshot(pool) {
  const [stats, activity, size] = await Promise.all([
    pool.query('SELECT xact_commit, xact_rollback, blks_read, blks_hit, tup_returned, tup_fetched, tup_inserted, tup_updated, tup_deleted FROM pg_stat_database WHERE datname=current_database()'),
    pool.query("SELECT count(*)::int AS connections, count(*) FILTER (WHERE state='active')::int AS active, count(*) FILTER (WHERE wait_event_type IS NOT NULL)::int AS waiting FROM pg_stat_activity WHERE datname=current_database()"),
    pool.query('SELECT pg_database_size(current_database())::bigint AS bytes')
  ]);
  return {
    databaseCounters: stats.rows[0] || {},
    connections: activity.rows[0] || {},
    databaseSizeBytes: Number(size.rows[0]?.bytes || 0)
  };
}

async function inspectAllRankRankLookup(pool, periodAccountId = null) {
  await pool.query('ANALYZE all_rank_monthly_standings');
  const periodResult = await pool.query(
    "SELECT date_trunc('month',now() AT TIME ZONE 'Asia/Jakarta')::date AS period_start"
  );
  const periodStart = periodResult.rows[0].period_start;
  const sampleResult = periodAccountId
    ? { rows: [{ account_id: periodAccountId }] }
    : await pool.query(`SELECT account_id
        FROM all_rank_monthly_standings
        WHERE period_start=$1
        ORDER BY points ASC,(goals_for-goals_against) ASC,
          goals_for ASC,won ASC,club_name DESC,account_id DESC
        LIMIT 1`,[periodStart]);
  const sampleAccountId = sampleResult.rows[0]?.account_id;
  if (!sampleAccountId) throw new Error('all_rank_capacity_probe_account_missing');
  const explained = await pool.query(`EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)
    SELECT COUNT(*)::int
    FROM all_rank_monthly_standings ahead
    JOIN all_rank_monthly_standings me ON me.period_start=ahead.period_start
    WHERE ahead.period_start=$1 AND me.account_id=$2
      AND ROW(-ahead.points,ahead.goals_against-ahead.goals_for,-ahead.goals_for,-ahead.won,ahead.club_name,ahead.account_id)
        < ROW(-me.points,me.goals_against-me.goals_for,-me.goals_for,-me.won,me.club_name,me.account_id)`,
    [periodStart, sampleAccountId]
  );
  const report = explained.rows[0]?.['QUERY PLAN']?.[0];
  const nodes = [];
  function visit(node) {
    if (!node || typeof node !== 'object') return;
    nodes.push({
      nodeType: node['Node Type'] || null,
      indexName: node['Index Name'] || null,
      planRows: node['Plan Rows'] ?? null,
      actualRows: node['Actual Rows'] ?? null,
      actualLoops: node['Actual Loops'] ?? null,
      actualTotalTimeMs: node['Actual Total Time'] ?? null,
      sharedHitBlocks: node['Shared Hit Blocks'] ?? null,
      sharedReadBlocks: node['Shared Read Blocks'] ?? null
    });
    for (const child of node.Plans || []) visit(child);
  }
  visit(report?.Plan);
  return {
    sampleAccountId,
    planningTimeMs: report?.['Planning Time'] ?? null,
    executionTimeMs: report?.['Execution Time'] ?? null,
    usesRankKeyIndex: nodes.some((node) => node.indexName === 'all_rank_monthly_standings_rank_key_idx'),
    nodes
  };
}

async function seedSyntheticData(pool, count, activeCount) {
  const users = Array.from({ length: count }, () => {
    const id = randomUUID();
    const accessToken = randomBytes(32).toString('base64url');
    const refreshToken = randomBytes(32).toString('base64url');
    return {
      id,
      email: 'capacity-' + id + '@example.invalid',
      accessToken,
      accessHash: sha(accessToken),
      refreshHash: sha(refreshToken)
    };
  });
  const ids = users.map((user) => user.id);
  // Spread active players across the complete seeded leaderboard, not just its first rows.
  const activeIndexes = Array.from({ length: activeCount }, (_, index) =>
    Math.min(count - 1, Math.floor(((index + 0.5) * count) / activeCount))
  );
  const activeUsers = activeIndexes.map((index) => users[index]);
  const activeIds = activeUsers.map((user) => user.id);
  const expiresAt = Math.floor(Date.now() / 1000) + 3600;

  await pool.query(
    'INSERT INTO accounts(id,email) SELECT x.account_id,x.email FROM unnest($1::uuid[],$2::text[]) AS x(account_id,email)',
    [ids, users.map((user) => user.email)]
  );
  await pool.query(
    'INSERT INTO sessions(account_id,access_hash,refresh_hash,access_expires_at,refresh_expires_at) SELECT x.account_id,x.access_hash,x.refresh_hash,$3,$3 FROM unnest($1::uuid[],$2::text[],$4::text[]) AS x(account_id,access_hash,refresh_hash)',
    [ids, users.map((user) => user.accessHash), expiresAt, users.map((user) => user.refreshHash)]
  );
  await pool.query(
    "INSERT INTO online_queue(account_id,team,live,queue_mode,last_seen_at) SELECT id,'{}'::jsonb,false,'all_rank',now() FROM unnest($1::uuid[]) AS x(id)",
    [ids]
  );
  await pool.query(
    "INSERT INTO cloud_career_saves(account_id,slot_id,revision,payload,payload_sha256,payload_bytes) SELECT id,'capacity-slot',1,decode(repeat('ab',256),'hex'),repeat('a',64),512 FROM unnest($1::uuid[]) AS x(id)",
    [ids]
  );
  await pool.query(
    "INSERT INTO global_chat_messages(account_id,room_key,body) SELECT x.account_id,'global','capacity seed ' || g.n::text FROM unnest($1::uuid[]) AS x(account_id) CROSS JOIN generate_series(1,1) AS g(n)",
    [ids]
  );
  await pool.query(
    "INSERT INTO all_rank_monthly_standings(period_start,account_id,club_name,played,won,drawn,lost,goals_for,goals_against,points) SELECT date_trunc('month',now() AT TIME ZONE 'Asia/Jakarta')::date,id,'Capacity FC ' || row_number() OVER (),10,5,2,3,15,10,17 FROM unnest($1::uuid[]) AS x(id)",
    [ids]
  );
  const matches = await pool.query(
    "WITH users AS (SELECT id,ord FROM unnest($1::uuid[]) WITH ORDINALITY AS src(id,ord)) INSERT INTO online_matches(home_account,away_account,home_team,away_team,live,started_at) SELECT home.id,away.id,jsonb_build_object('synthetic',true),jsonb_build_object('synthetic',true),true,now()-interval '10 seconds' FROM users home JOIN users away ON away.ord=home.ord+1 WHERE mod(home.ord,2)=1 RETURNING id,home_account,away_account",
    [activeIds]
  );
  const matchIds = matches.rows.map((row) => row.id);
  if (!matchIds.length) throw new Error('Could not seed synthetic live matches.');
  await pool.query(
    "INSERT INTO online_live_events(match_id,minute,side,kind,payload) SELECT id,1,0,'T','{}'::jsonb FROM unnest($1::uuid[]) AS x(id)",
    [matchIds]
  );

  const matchByAccount = new Map();
  for (const match of matches.rows) {
    matchByAccount.set(match.home_account, match.id);
    matchByAccount.set(match.away_account, match.id);
  }
  return { users, activeUsers, activeIndexes, matchByAccount, seededMatches: matchIds.length };
}

const mixedRoutes = [
  { name: 'chat_read', method: 'GET', path: '/v1/chat/messages?room=global&limit=50', expected: 200 },
  { name: 'chat_write', method: 'POST', path: '/v1/chat/messages', expected: 201, body: (id, iteration) => ({ room: 'global', body: 'capacity-' + id.slice(0, 8) + '-' + iteration }) },
  { name: 'cloud_saves_list', method: 'GET', path: '/v1/cloud/saves', expected: 200 },
  { name: 'cloud_usage', method: 'GET', path: '/v1/cloud/usage', expected: 200 },
  { name: 'leaderboard', method: 'GET', path: '/v1/online/all-rank', expected: 200 },
  { name: 'queue_poll', method: 'GET', path: '/v1/online/queue', expected: 200 },
  { name: 'live_state', method: 'GET', path: null, expected: 200, live: true }
];

async function runStage(pool, seed, profile, vus, seconds) {
  const before = await databaseSnapshot(pool);
  const deadline = Date.now() + seconds * 1000;
  const latencies = [];
  const statusCounts = {};
  const routeStats = {};
  const errorSamples = [];
  let requests = 0;
  let failures = 0;

  const workers = Array.from({ length: vus }, async (_, workerId) => {
    const user = seed.activeUsers[workerId];
    const token = user.accessToken;
    let iteration = 0;
    let nextStart = performance.now();

    while (Date.now() < deadline) {
      let route;
      if (profile === 'live_sync') {
        route = { name: 'live_state', method: 'GET', path: '/v1/online/live/' + seed.matchByAccount.get(user.id) + '?since=0', expected: 200 };
      } else {
        route = mixedRoutes[(workerId + iteration) % mixedRoutes.length];
        if (route.live) {
          route = { ...route, path: '/v1/online/live/' + seed.matchByAccount.get(user.id) + '?since=0' };
        }
      }

      const routeName = route.name || 'live_state';
      const routeMetric = routeStats[routeName] || (routeStats[routeName] = {
        requests: 0,
        failures: 0,
        statusCounts: {},
        latencies: []
      });
      const started = performance.now();
      try {
        const headers = {
          authorization: 'Bearer ' + token,
          accept: 'application/json',
          'cache-control': 'no-cache'
        };
        const init = {
          method: route.method,
          headers,
          signal: AbortSignal.timeout(requestTimeoutMs)
        };
        if (route.body) {
          headers['content-type'] = 'application/json';
          init.body = JSON.stringify(route.body(user.id, iteration));
        }
        const response = await fetch(baseUrl + route.path, init);
        await response.arrayBuffer();
        const elapsed = performance.now() - started;
        latencies.push(elapsed);
        routeMetric.latencies.push(elapsed);
        statusCounts[response.status] = (statusCounts[response.status] || 0) + 1;
        routeMetric.statusCounts[response.status] = (routeMetric.statusCounts[response.status] || 0) + 1;
        requests += 1;
        routeMetric.requests += 1;
        if (!response.ok) {
          failures += 1;
          routeMetric.failures += 1;
          if (errorSamples.length < 20) errorSamples.push({ route: routeName, status: response.status, path: route.path });
        }
      } catch (error) {
        const elapsed = performance.now() - started;
        latencies.push(elapsed);
        routeMetric.latencies.push(elapsed);
        requests += 1;
        failures += 1;
        routeMetric.requests += 1;
        routeMetric.failures += 1;
        if (errorSamples.length < 20) errorSamples.push({ route: routeName, path: route.path, error: error?.name || 'request_error' });
      }

      iteration += 1;
      nextStart += requestIntervalMs;
      const waitMs = nextStart - performance.now();
      if (waitMs > 0) await sleep(waitMs);
    }
  });

  await Promise.all(workers);
  const latency = summarizeLatency(latencies);
  const errorRatePercent = requests ? Number((failures / requests * 100).toFixed(3)) : 100;
  const perRoute = Object.fromEntries(Object.entries(routeStats).map(([name, metric]) => [
    name,
    {
      requests: metric.requests,
      failures: metric.failures,
      errorRatePercent: metric.requests ? Number((metric.failures / metric.requests * 100).toFixed(3)) : 0,
      statusCounts: metric.statusCounts,
      latencyMs: summarizeLatency(metric.latencies)
    }
  ]));
  const capacityGate = evaluateCapacityGates({
    overallP95Ms: latency.p95,
    routeP95Ms: Object.fromEntries(Object.entries(perRoute).map(([name, value]) => [name, value.latencyMs.p95])),
    errorRatePercent,
    routeErrorRatePercent: Object.fromEntries(Object.entries(perRoute).map(([name, value]) => [name, value.errorRatePercent])),
    maxP95Ms: p95LimitMs,
    maxErrorRatePercent: errorLimitPercent
  });
  const after = await databaseSnapshot(pool);
  const result = {
    profile,
    virtualUsers: vus,
    durationSeconds: seconds,
    requestIntervalMs,
    requests,
    requestsPerSecond: Number((requests / seconds).toFixed(2)),
    failures,
    errorRatePercent,
    statusCounts,
    latencyMs: latency,
    perRoute,
    databaseBefore: before,
    databaseAfter: after,
    capacityGate,
    pass: capacityGate.pass
  };
  if (errorSamples.length) result.errorSamples = errorSamples;
  return result;
}

async function main() {
  assertIsolatedTarget();
  if (!Number.isInteger(maxVus) || ![100, 300, 500, 1000].includes(maxVus)) {
    throw new Error('--max-vus must be one of 100, 300, 500, or 1000.');
  }
  if (!Number.isInteger(syntheticAccountCount) || syntheticAccountCount < maxVus || syntheticAccountCount > 50000) {
    throw new Error('--accounts must be an integer at least as large as --max-vus and no greater than 50000.');
  }
  if (!Number.isInteger(stageSeconds) || stageSeconds < 10 || stageSeconds > 60) {
    throw new Error('--stage-seconds must be between 10 and 60.');
  }

  const pool = new pg.Pool({ connectionString: databaseUrl, max: 2, connectionTimeoutMillis: 5000 });
  const report = {
    generatedAt: new Date().toISOString(),
    target: baseUrl,
    database: 'keeyx_capacity_test',
    apiPoolMaxPerProcess: Number(process.env.PG_POOL_MAX || 10),
    runner: {
      platform: process.platform,
      architecture: process.arch,
      cpuCount: os.cpus().length,
      totalMemoryBytes: os.totalmem(),
      loadAverage: os.loadavg()
    },
    syntheticUsers: maxVus,
    syntheticAccounts: syntheticAccountCount,
    seededData: {},
    thresholds: {
      p95MaxMs: p95LimitMs,
      maxErrorRatePercent: errorLimitPercent,
      note: 'Preliminary staging gates only; not production SLOs or proof of real-world capacity.'
    },
    profiles: {}
  };

  let exitCode = 0;
  try {
    const seed = await seedSyntheticData(pool, syntheticAccountCount, maxVus);
    report.diagnostics = {
      allRankCurrentAccountRank: await inspectAllRankRankLookup(pool)
    };
    console.log(JSON.stringify({
      diagnostic: 'all_rank_current_account_rank',
      usesRankKeyIndex: report.diagnostics.allRankCurrentAccountRank.usesRankKeyIndex,
      executionTimeMs: report.diagnostics.allRankCurrentAccountRank.executionTimeMs,
      nodes: report.diagnostics.allRankCurrentAccountRank.nodes
    }));
    report.seededData = { accounts: seed.users.length, activeVirtualUsers: maxVus, liveMatches: seed.seededMatches, activeAccountsSpread: { firstIndex: seed.activeIndexes[0], lastIndex: seed.activeIndexes.at(-1) }, chatMessages: syntheticAccountCount, cloudSaveSlots: syntheticAccountCount, leaderboardRows: syntheticAccountCount, queueEntries: syntheticAccountCount };
    const stages = [100, 300, 500, 1000].filter((value) => value <= maxVus);

    for (const profile of ['live_sync', 'mixed_backend']) {
      const results = [];
      let firstFailingVus = null;
      for (const vus of stages) {
        const result = await runStage(pool, seed, profile, vus, stageSeconds);
        results.push(result);
        console.log(JSON.stringify({ profile, virtualUsers: vus, requestsPerSecond: result.requestsPerSecond, failures: result.failures, p95Ms: result.latencyMs.p95, pass: result.pass }));
        if (!result.pass) {
          firstFailingVus = vus;
          break;
        }
      }
      report.profiles[profile] = {
        highestPassingVus: results.filter((item) => item.pass).at(-1)?.virtualUsers || 0,
        firstFailingVus,
        stages: results
      };
    }

    const allStagesPassed = Object.values(report.profiles).every((profile) => profile.highestPassingVus === maxVus);
    if (!allStagesPassed) exitCode = 1;
  } finally {
    await pool.end();
    report.completedAt = new Date().toISOString();
    await writeFile(outputPath, JSON.stringify(report, null, 2));
    console.log('CAPACITY_REPORT=' + outputPath);
  }
  return exitCode;
}

main().then((code) => {
  process.exitCode = code;
}).catch(async (error) => {
  console.error('Capacity staging test failed:', error?.message || error);
  try {
    await writeFile(outputPath, JSON.stringify({ generatedAt: new Date().toISOString(), failed: true, error: error?.message || String(error) }, null, 2));
  } catch {}
  process.exitCode = 1;
});
