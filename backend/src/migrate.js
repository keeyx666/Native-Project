import { readFile } from 'node:fs/promises';
import pg from 'pg';
if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');
const pool = new pg.Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.PGSSLMODE === 'disable' ? false : { rejectUnauthorized: true } });
const migrationFiles = [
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
  '012_admin_security_alerts.sql',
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
  '035_vip_tier_schema.sql',
  '036_gm_accounts_ledger.sql',
  "037_all_rank_monthly_leaderboard.sql",
  "038_all_rank_profiles.sql",
  "039_all_rank_reward_tiers.sql",
  "040_all_rank_stakes.sql",
  "041_global_chat.sql",
  "042_all_rank_points_only.sql",
  "043_xsave_signing_rate_limits.sql",
  "044_online_league_matchday_squad.sql",
  "045_manual_wallet_topups.sql",
  "046_global_chat_indonesia.sql",
  "047_vip_signing_keys.sql",
  "048_online_queue_liveness.sql",
  "049_all_rank_covering_order.sql",
  "050_all_rank_lexicographic_rank_key.sql",
  "051_cloud_career_save_heads.sql",
  "052_cloud_career_save_head_sync.sql",
  "053_cloud_career_save_head_noop_guard.sql",
  "054_vip_annual_price_cap.sql",
  "055_vip_annual_price_constraint.sql",
  "056_online_match_server_results.sql",
  "057_account_language.sql",
  "058_chat_restrictions.sql"
];

try {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS keeyx_schema_migrations (
      filename VARCHAR(128) PRIMARY KEY,
      applied_at TIMESTAMPTZ NOT NULL DEFAULT now()
    )
  `);

  // The previous release applied migrations 001-046 without a ledger.
  // Migration 046's named constraint is a reliable completion marker for that schema.
  const legacy = await pool.query(`
    SELECT EXISTS (
      SELECT 1 FROM pg_constraint
      WHERE conname = 'global_chat_messages_room_key_check'
        AND conrelid = to_regclass('public.global_chat_messages')
    ) AS fully_migrated
  `);
  if (legacy.rows[0]?.fully_migrated) {
    await pool.query(
      `INSERT INTO keeyx_schema_migrations(filename)
       SELECT unnest($1::text[]) ON CONFLICT(filename) DO NOTHING`,
      [migrationFiles.slice(0, 46)]
    );
    console.log('Recognized existing schema: migrations 001-046 already applied');
  }

  for (const file of migrationFiles) {
    const applied = await pool.query(
      'SELECT 1 FROM keeyx_schema_migrations WHERE filename = $1',
      [file]
    );
    if (applied.rowCount) continue;

    const sql = await readFile(new URL(`../migrations/${file}`, import.meta.url), 'utf8');
    await pool.query(sql);
    await pool.query(
      'INSERT INTO keeyx_schema_migrations(filename) VALUES($1) ON CONFLICT(filename) DO NOTHING',
      [file]
    );
    console.log(`Applied ${file}`);
  }
} finally {
  await pool.end();
}
