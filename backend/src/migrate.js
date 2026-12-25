import { readFile } from 'node:fs/promises';
import pg from 'pg';
if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');
const pool = new pg.Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.PGSSLMODE === 'disable' ? false : { rejectUnauthorized: true } });
try {
  for (const file of ['001_initial.sql', '002_payments.sql', '003_paypal.sql', '004_midtrans.sql', '005_wallet.sql', '006_wallet_vip_purchase.sql', '007_admin_console.sql', '008_admin_approvals.sql', '009_admin_mfa_roles.sql', '010_admin_staff.sql', '011_admin_security_monitoring.sql', '012_admin_security_alerts.sql', '013_competitive_roster_baselines.sql', '014_competitive_save_validation_events.sql', '015_competitive_validation_fail_closed.sql', '016_player_identity_catalog.sql', '017_career_identity_events.sql', '018_online_match_rank.sql', '019_online_live.sql', '020_online_leagues.sql', '021_system_managed_online_leagues.sql', '022_online_league_movements.sql', '023_online_league_next_season.sql', '024_online_league_rewards_stats.sql', '025_online_player_season_stats.sql', '026_online_player_transfers.sql', '027_online_transfer_offers.sql', '028_online_transfer_finances.sql', '029_online_player_contracts.sql', '030_push_device_tokens.sql', '031_online_european_qualifications.sql', '032_online_league_14_day_schedule.sql', '033_online_player_extended_stats.sql', '034_cloud_career_saves.sql', '035_vip_tier_schema.sql', '036_gm_accounts_ledger.sql', '037_all_rank_monthly_leaderboard.sql', '038_all_rank_profiles.sql', '039_all_rank_reward_tiers.sql', '040_all_rank_stakes.sql', '041_global_chat.sql', '042_all_rank_points_only.sql', '043_xsave_signing_rate_limits.sql', '044_online_league_matchday_squad.sql', '045_manual_wallet_topups.sql', '046_global_chat_indonesia.sql']) {
    const sql = await readFile(new URL(`../migrations/${file}`, import.meta.url), 'utf8');
    await pool.query(sql);
    console.log(`Applied ${file}`);
  }
} finally { await pool.end(); }
