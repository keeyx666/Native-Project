import { readFile } from 'node:fs/promises';
import { createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { resolve } from 'node:path';
import pg from 'pg';

export const MIGRATION_FILES = [
  "001_initial.sql",
  "002_payments.sql",
  "003_paypal.sql",
  "004_midtrans.sql",
  "005_wallet.sql",
  "006_wallet_vip_purchase.sql",
  "007_admin_console.sql",
  "008_admin_approvals.sql",
  "009_admin_mfa_roles.sql",
  "010_admin_staff.sql",
  "011_admin_security_monitoring.sql",
  "012_admin_security_alerts.sql",
  "013_competitive_roster_baselines.sql",
  "014_competitive_save_validation_events.sql",
  "015_competitive_validation_fail_closed.sql",
  "016_player_identity_catalog.sql",
  "017_career_identity_events.sql",
  "018_online_match_rank.sql",
  "019_online_live.sql",
  "020_online_leagues.sql",
  "021_system_managed_online_leagues.sql",
  "022_online_league_movements.sql",
  "023_online_league_next_season.sql",
  "024_online_league_rewards_stats.sql",
  "025_online_player_season_stats.sql",
  "026_online_player_transfers.sql",
  "027_online_transfer_offers.sql",
  "028_online_transfer_finances.sql",
  "029_online_player_contracts.sql",
  "030_push_device_tokens.sql",
  "031_online_european_qualifications.sql",
  "032_online_league_14_day_schedule.sql",
  "033_online_player_extended_stats.sql",
  "034_cloud_career_saves.sql",
  "035_gm_accounts_ledger.sql"
];
const LOCK_KEY = 'KEEYX_SCHEMA_MIGRATIONS_V1';
const LEDGER_SQL = `
  CREATE TABLE IF NOT EXISTS schema_migrations (
    filename TEXT PRIMARY KEY,
    checksum CHAR(64) NOT NULL,
    applied_at TIMESTAMPTZ NOT NULL DEFAULT now()
  )
`;

function checksum(content) {
  return createHash('sha256').update(content).digest('hex');
}

async function ensureLedger(client) {
  await client.query(LEDGER_SQL);
}

async function assertFreshOrTracked(client) {
  const result = await client.query(`
    SELECT EXISTS (
      SELECT 1 FROM information_schema.tables
      WHERE table_schema='public' AND table_name <> 'schema_migrations'
    ) AS has_application_tables
  `);
  const history = await client.query('SELECT count(*)::int AS count FROM schema_migrations');
  if (result.rows[0]?.has_application_tables && Number(history.rows[0]?.count || 0) === 0) {
    throw new Error('untracked_database_detected: existing application tables have no schema_migrations history; inspect and baseline explicitly before applying migrations');
  }
}

export async function runMigrations({ client, migrationDir, files = MIGRATION_FILES, mode = 'apply', logger = console }) {
  await client.query('SELECT pg_advisory_lock(hashtext($1))', [LOCK_KEY]);
  try {
    await ensureLedger(client);
    await assertFreshOrTracked(client);
    const applied = await client.query('SELECT filename, checksum FROM schema_migrations ORDER BY filename');
    const byName = new Map(applied.rows.map(row => [row.filename, row.checksum.trim()]));
    const report = [];
    for (const filename of files) {
      const sql = await readFile(new URL(filename, migrationDir), 'utf8');
      const digest = checksum(sql);
      const recorded = byName.get(filename);
      if (recorded) {
        if (recorded !== digest) throw new Error(`migration_checksum_mismatch: ${filename}; applied migration source has changed`);
        report.push({ filename, status: 'applied' });
        continue;
      }
      if (mode === 'status') {
        report.push({ filename, status: 'pending' });
        continue;
      }
      await client.query('BEGIN');
      try {
        await client.query(sql);
        await client.query(
          'INSERT INTO schema_migrations(filename, checksum) VALUES($1,$2)',
          [filename, digest]
        );
        await client.query('COMMIT');
        report.push({ filename, status: 'applied_now' });
        logger.log?.(`Applied ${filename}`);
      } catch (error) {
        await client.query('ROLLBACK');
        error.message = `migration_failed: ${filename}: ${error.message}`;
        throw error;
      }
    }
    return report;
  } finally {
    await client.query('SELECT pg_advisory_unlock(hashtext($1))', [LOCK_KEY]);
  }
}

const isMain = process.argv[1] && fileURLToPath(import.meta.url) === resolve(process.argv[1]);
if (isMain) {
  if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');
  const pool = new pg.Pool({
    connectionString: process.env.DATABASE_URL,
    ssl: process.env.PGSSLMODE === 'disable' ? false : { rejectUnauthorized: true }
  });
  const client = await pool.connect();
  try {
    const mode = process.argv.includes('--status') ? 'status' : 'apply';
    const report = await runMigrations({
      client,
      migrationDir: new URL('../migrations/', import.meta.url),
      mode
    });
    if (mode === 'status') {
      for (const row of report) console.log(`${row.status.toUpperCase()} ${row.filename}`);
    }
  } finally {
    client.release();
    await pool.end();
  }
}
