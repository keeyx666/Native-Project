# KeeyX Phase 61 — Backup Storage Cost & Capacity Monitoring

Adds a read-only operator report for local encrypted backup storage, optional operator-supplied offsite usage/capacity, projected capacity, and estimated monthly storage cost.

## Run

From `backend/`:

```sh
npm run storage:report
```

Optional environment values:

- `BACKUP_DIR`: local backup directory (default `./backups`)
- `OFFSITE_STORAGE_USED_BYTES`: latest offsite bytes from provider usage export
- `STORAGE_CAPACITY_BYTES`: configured capacity or budget threshold in bytes
- `STORAGE_COST_PER_GIB_MONTH`: provider price per GiB-month
- `STORAGE_COST_CURRENCY`: currency label (default `IDR`)
- `STORAGE_FORECAST_DAYS`: forecast horizon (default 30, max 365)
- `STORAGE_REPORT_FILE`: optional JSON output path

## Safety and interpretation

The report only reads local backup metadata and optionally accepts operator-provided cloud usage values. It does not call cloud APIs, infer provider prices, change retention, or delete files. Without capacity/pricing inputs, those fields remain `unknown`/`null`. The growth projection is indicative and should not be treated as a billing quote.

## Verification

Run `npm test` from `backend/`. Production provider billing integration and live storage measurements are not configured by this phase.
