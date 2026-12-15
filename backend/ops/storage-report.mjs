import { readdir, lstat, readFile, writeFile } from 'node:fs/promises';
import { resolve, join } from 'node:path';

const GIB = 1024 ** 3;

export function estimateStorage({ localBytes, offsiteBytes = null, capacityBytes = null, costPerGiBMonth = null, dailyGrowthBytes = null, forecastDays = 30 }) {
  const trackedBytes = localBytes + (offsiteBytes ?? 0);
  const projectedBytes = trackedBytes + Math.max(0, dailyGrowthBytes ?? 0) * forecastDays;
  return {
    tracked_bytes: trackedBytes,
    projected_bytes: projectedBytes,
    capacity_bytes: capacityBytes,
    utilization_percent: capacityBytes > 0 ? Number((trackedBytes / capacityBytes * 100).toFixed(2)) : null,
    projected_utilization_percent: capacityBytes > 0 ? Number((projectedBytes / capacityBytes * 100).toFixed(2)) : null,
    estimated_monthly_cost: costPerGiBMonth !== null ? Number((trackedBytes / GIB * costPerGiBMonth).toFixed(2)) : null,
    cost_currency: process.env.STORAGE_COST_CURRENCY || 'IDR',
    forecast_days: forecastDays,
    capacity_status: capacityBytes === null ? 'unknown' : projectedBytes >= capacityBytes ? 'projected_full' : trackedBytes / capacityBytes >= 0.85 ? 'warning' : 'normal'
  };
}

export async function collectStorageReport(env = process.env) {
  const dir = resolve(env.BACKUP_DIR || './backups');
  let entries = [];
  try { entries = await readdir(dir, { withFileTypes: true }); }
  catch (error) { if (error.code !== 'ENOENT') throw error; }
  let localBytes = 0, backupCount = 0, oldest = null, newest = null;
  const files = [];
  for (const entry of entries) {
    if (!entry.isFile() || !/^keeyx-.*\.kxbak(?:\.tag|\.sha256)?$/.test(entry.name)) continue;
    const path = join(dir, entry.name), info = await lstat(path);
    if (!info.isFile() || info.isSymbolicLink()) continue;
    localBytes += info.size;
    if (entry.name.endsWith('.kxbak')) {
      backupCount++;
      const date = info.mtime.toISOString();
      oldest = !oldest || date < oldest ? date : oldest;
      newest = !newest || date > newest ? date : newest;
      files.push({ bytes: info.size, modified_at: date });
    }
  }
  files.sort((a, b) => a.modified_at.localeCompare(b.modified_at));
  const growth = files.length > 1 ? Math.max(0, (files.at(-1).bytes - files[0].bytes) / Math.max(1, (new Date(files.at(-1).modified_at) - new Date(files[0].modified_at)) / 86400000)) : null;
  const numberOrNull = value => value === undefined || value === '' ? null : Number(value);
  const offsiteBytes = numberOrNull(env.OFFSITE_STORAGE_USED_BYTES);
  const capacityBytes = numberOrNull(env.STORAGE_CAPACITY_BYTES);
  const costPerGiBMonth = numberOrNull(env.STORAGE_COST_PER_GIB_MONTH);
  const metrics = estimateStorage({ localBytes, offsiteBytes, capacityBytes, costPerGiBMonth, dailyGrowthBytes: growth, forecastDays: Math.max(1, Math.min(365, Number(env.STORAGE_FORECAST_DAYS || 30))) });
  return {
    generated_at: new Date().toISOString(),
    source: 'local_backup_directory_and_optional_operator_supplied_offsite_metrics',
    local: { directory: dir, bytes: localBytes, backup_count: backupCount, oldest_backup_at: oldest, newest_backup_at: newest },
    offsite: offsiteBytes === null ? { status: 'unknown', bytes: null } : { status: 'operator_reported', bytes: offsiteBytes },
    metrics,
    notes: ['Cloud usage and pricing are estimates only unless supplied from a provider billing/usage export.', 'Capacity is unknown unless STORAGE_CAPACITY_BYTES is configured.', 'This report is read-only and never deletes backup objects.']
  };
}

if (process.argv[1] && import.meta.url === new URL(`file://${resolve(process.argv[1])}`).href) {
  const report = await collectStorageReport();
  const output = process.env.STORAGE_REPORT_FILE;
  if (output) await writeFile(resolve(output), `${JSON.stringify(report, null, 2)}\n`, { mode: 0o600 });
  process.stdout.write(`${JSON.stringify(report, null, 2)}\n`);
}
