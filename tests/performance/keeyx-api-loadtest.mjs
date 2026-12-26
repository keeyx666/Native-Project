import { writeFile } from 'node:fs/promises';

const baseUrl = (process.env.BASE_URL || 'http://127.0.0.1:8080').replace(/\/$/, '');
const stages = [10, 25, 50, 100, 200, 300, 500, 750, 1000];
const durationMs = 12_000;
const thinkTimeMs = 1_000;
const timeoutMs = 8_000;
const routes = ['/healthz', '/v1/payments/catalog', '/v1/promo'];

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const percentile = (values, p) => {
  if (!values.length) return null;
  const sorted = [...values].sort((a, b) => a - b);
  return Number(sorted[Math.max(0, Math.ceil(p * sorted.length) - 1)].toFixed(1));
};

async function runStage(vus) {
  const deadline = Date.now() + durationMs;
  const latencies = [];
  const statusCounts = {};
  const errors = [];
  let requests = 0;

  const workers = Array.from({ length: vus }, async (_, workerId) => {
    let routeIndex = workerId % routes.length;
    while (Date.now() < deadline) {
      const path = routes[routeIndex];
      routeIndex = (routeIndex + 1) % routes.length;
      const started = performance.now();
      try {
        const response = await fetch(baseUrl + path, {
          method: 'GET',
          headers: { accept: 'application/json', 'cache-control': 'no-cache' },
          signal: AbortSignal.timeout(timeoutMs)
        });
        const elapsed = performance.now() - started;
        latencies.push(elapsed);
        statusCounts[response.status] = (statusCounts[response.status] || 0) + 1;
        requests++;
        await response.arrayBuffer();
        if (!response.ok) errors.push({ path, status: response.status });
      } catch (error) {
        requests++;
        errors.push({ path, error: error?.name || 'request_error' });
      }
      await sleep(thinkTimeMs);
    }
  });

  await Promise.all(workers);
  const failed = errors.length;
  const failureRate = requests ? failed / requests : 1;
  const result = {
    virtualUsers: vus,
    durationSeconds: durationMs / 1000,
    requests,
    requestsPerSecond: Number((requests / (durationMs / 1000)).toFixed(2)),
    failures: failed,
    failureRatePercent: Number((failureRate * 100).toFixed(2)),
    statusCounts,
    latencyMs: {
      p50: percentile(latencies, 0.50),
      p95: percentile(latencies, 0.95),
      p99: percentile(latencies, 0.99),
      max: latencies.length ? Number(Math.max(...latencies).toFixed(1)) : null
    },
    pass: failed === 0 && percentile(latencies, 0.95) !== null && percentile(latencies, 0.95) <= 1000
  };
  return result;
}

const results = [];
let stoppedAt = null;
console.log(`KeeyX API isolated read-only load test: ${baseUrl}`);
console.log(`Profile: 1 request per virtual user per second; routes: ${routes.join(', ')}`);

for (const vus of stages) {
  const result = await runStage(vus);
  results.push(result);
  console.log(JSON.stringify(result));
  if (!result.pass) {
    stoppedAt = vus;
    console.log(`Stopping ramp at ${vus} VUs: failure threshold or p95 latency threshold reached.`);
    break;
  }
}

const highestPassingVus = results.filter((item) => item.pass).at(-1)?.virtualUsers ?? 0;
const report = {
  generatedAt: new Date().toISOString(),
  target: baseUrl,
  profile: 'read-only; one request per virtual user per second',
  routes,
  durationPerStageSeconds: durationMs / 1000,
  highestPassingVus,
  firstFailedStage: stoppedAt,
  results
};
await writeFile('keeyx-loadtest-results.json', JSON.stringify(report, null, 2));
console.log('LOADTEST_REPORT=' + JSON.stringify(report));
if (!highestPassingVus) process.exitCode = 1;
