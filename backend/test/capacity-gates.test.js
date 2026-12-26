import test from 'node:test';
import assert from 'node:assert/strict';
import { evaluateCapacityGates } from '../src/capacity-gates.mjs';

const limits = { maxP95Ms: 3000, maxErrorRatePercent: 0.5 };

test('a fast aggregate cannot hide a cloud upload route above the p95 limit', () => {
  const result = evaluateCapacityGates({
    ...limits,
    overallP95Ms: 2987.8,
    routeP95Ms: { cloud_upload: 3051.1, cloud_download: 1625.5 },
    errorRatePercent: 0,
    routeErrorRatePercent: { cloud_upload: 0, cloud_download: 0 }
  });
  assert.equal(result.pass, false);
  assert.deepEqual(result.failedLatencyChecks, [
    { name: 'route:cloud_upload', p95Ms: 3051.1 }
  ]);
});

test('a route-specific error rate above the limit fails even when aggregate errors are lower', () => {
  const result = evaluateCapacityGates({
    ...limits,
    overallP95Ms: 500,
    routeP95Ms: { otp_request: 450, otp_verify: 550 },
    errorRatePercent: 0.1,
    routeErrorRatePercent: { otp_request: 1, otp_verify: 0 }
  });
  assert.equal(result.pass, false);
  assert.deepEqual(result.failedErrorRateChecks, [
    { name: 'route:otp_request', errorRatePercent: 1 }
  ]);
});

test('a user-visible end-to-end latency check participates in the same gate', () => {
  const result = evaluateCapacityGates({
    ...limits,
    overallP95Ms: 1200,
    routeP95Ms: { otp_request: 1100, otp_verify: 900, smtp_delivery: 5 },
    additionalP95Ms: { full_otp_flow: 3548.1 },
    errorRatePercent: 0,
    routeErrorRatePercent: { otp_request: 0, otp_verify: 0, smtp_delivery: 0 }
  });
  assert.equal(result.pass, false);
  assert.deepEqual(result.failedLatencyChecks, [
    { name: 'additional:full_otp_flow', p95Ms: 3548.1 }
  ]);
});

test('a stage passes only when aggregate, every route, and all error rates meet the limits', () => {
  const result = evaluateCapacityGates({
    ...limits,
    overallP95Ms: 1200,
    routeP95Ms: { cloud_upload: 1800, cloud_download: 900 },
    errorRatePercent: 0,
    routeErrorRatePercent: { cloud_upload: 0, cloud_download: 0 }
  });
  assert.equal(result.pass, true);
  assert.deepEqual(result.failedLatencyChecks, []);
  assert.deepEqual(result.failedErrorRateChecks, []);
});

test('missing latency samples fail closed instead of being treated as a pass', () => {
  const result = evaluateCapacityGates({
    ...limits,
    overallP95Ms: null,
    routeP95Ms: { cloud_upload: null },
    errorRatePercent: 0,
    routeErrorRatePercent: { cloud_upload: 0 }
  });
  assert.equal(result.pass, false);
  assert.equal(result.failedLatencyChecks.length, 2);
});
