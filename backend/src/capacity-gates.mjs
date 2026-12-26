/**
 * Shared pass/fail evaluation for isolated capacity stages.
 * An aggregate percentile must never hide a slow or error-prone individual route.
 */
export function evaluateCapacityGates({
  overallP95Ms,
  routeP95Ms = {},
  additionalP95Ms = {},
  errorRatePercent,
  routeErrorRatePercent = {},
  maxP95Ms,
  maxErrorRatePercent
}) {
  if (!Number.isFinite(maxP95Ms) || maxP95Ms < 0) {
    throw new TypeError('maxP95Ms must be a non-negative finite number');
  }
  if (!Number.isFinite(maxErrorRatePercent) || maxErrorRatePercent < 0) {
    throw new TypeError('maxErrorRatePercent must be a non-negative finite number');
  }

  const latencyChecks = [
    { name: 'aggregate', p95Ms: overallP95Ms },
    ...Object.entries(routeP95Ms).map(([name, p95Ms]) => ({ name: 'route:' + name, p95Ms })),
    ...Object.entries(additionalP95Ms).map(([name, p95Ms]) => ({ name: 'additional:' + name, p95Ms }))
  ];
  const errorChecks = [
    { name: 'aggregate', errorRatePercent },
    ...Object.entries(routeErrorRatePercent).map(([name, value]) => ({
      name: 'route:' + name,
      errorRatePercent: value
    }))
  ];

  const failedLatencyChecks = latencyChecks.filter(({ p95Ms }) =>
    !Number.isFinite(p95Ms) || p95Ms > maxP95Ms
  );
  const failedErrorRateChecks = errorChecks.filter(({ errorRatePercent: value }) =>
    !Number.isFinite(value) || value > maxErrorRatePercent
  );

  return {
    pass: failedLatencyChecks.length === 0 && failedErrorRateChecks.length === 0,
    limits: { p95MaxMs: maxP95Ms, maxErrorRatePercent },
    failedLatencyChecks,
    failedErrorRateChecks
  };
}
