export const REGULAR_LEAGUE_ENTRY_FEE_GM = 25_000_000;
export const MATCH_ENTRY_FEE_GM = 10_000_000;
export const LEAGUE_PRIZE_GM = Object.freeze({ 1: 125_000_000, 2: 75_000_000, 3: 50_000_000, 4: 35_000_000, 5: 25_000_000, 6: 15_000_000, 7: 10_000_000, 8: 10_000_000 });
export const MATCH_WIN_REWARD_GM = 15_000_000;
export const MATCH_DRAW_REWARD_GM = 7_500_000;
export const ALL_RANK_REWARD_TIERS_GM = Object.freeze(
  Array.from({ length: 10 }, (_, index) => (index + 1) * 10_000_000)
);

export function matchRewardsForScore(homeGoals, awayGoals, homeTierGm = MATCH_ENTRY_FEE_GM, awayTierGm = MATCH_ENTRY_FEE_GM) {
  if (!Number.isSafeInteger(homeGoals) || homeGoals < 0 ||
      !Number.isSafeInteger(awayGoals) || awayGoals < 0) {
    throw new TypeError('invalid_match_score');
  }
  const validTier = tier => ALL_RANK_REWARD_TIERS_GM.includes(tier);
  if (!validTier(homeTierGm) || !validTier(awayTierGm)) throw new TypeError('invalid_all_rank_reward_tier');
  const homeWinReward = MATCH_WIN_REWARD_GM * (homeTierGm / MATCH_ENTRY_FEE_GM);
  const awayWinReward = MATCH_WIN_REWARD_GM * (awayTierGm / MATCH_ENTRY_FEE_GM);
  const homeDrawReward = MATCH_DRAW_REWARD_GM * (homeTierGm / MATCH_ENTRY_FEE_GM);
  const awayDrawReward = MATCH_DRAW_REWARD_GM * (awayTierGm / MATCH_ENTRY_FEE_GM);
  if (homeGoals > awayGoals) return { homeReward: homeWinReward, awayReward: 0 };
  if (awayGoals > homeGoals) return { homeReward: 0, awayReward: awayWinReward };
  return { homeReward: homeDrawReward, awayReward: awayDrawReward };
}

function validAmount(amount) {
  return Number.isSafeInteger(amount) && amount > 0;
}

/**
 * Apply a server-owned GM ledger entry using the caller's transaction client.
 * Caller must BEGIN/COMMIT/ROLLBACK the surrounding transaction.
 */
async function applyGmEntry(client, input) {
  const {
    accountId, amount, idempotencyKey, entryType,
    description, referenceType = null, referenceId = null
  } = input ?? {};

  if (!accountId || !validAmount(amount) ||
      typeof idempotencyKey !== 'string' || idempotencyKey.length < 1 || idempotencyKey.length > 160 ||
      typeof description !== 'string' || !description.trim() || description.length > 240) {
    throw new TypeError('invalid_gm_ledger_entry');
  }
  if (!['credit', 'debit', 'reward', 'refund', 'admin_adjustment'].includes(entryType)) {
    throw new TypeError('invalid_gm_entry_type');
  }

  await client.query(
    'INSERT INTO gm_accounts(account_id,balance) VALUES($1,0) ON CONFLICT(account_id) DO NOTHING',
    [accountId]
  );
  const locked = await client.query(
    'SELECT balance FROM gm_accounts WHERE account_id=$1 FOR UPDATE', [accountId]
  );
  const balance = Number(locked.rows[0].balance);

  const prior = await client.query(
    'SELECT id,entry_type,amount,balance_after FROM gm_ledger WHERE account_id=$1 AND idempotency_key=$2',
    [accountId, idempotencyKey]
  );
  if (prior.rowCount) return { replayed: true, entry: prior.rows[0], balance };

  const debit = entryType === 'debit';
  if (debit && balance < amount) {
    return { replayed: false, error: 'insufficient_gm', required: amount, balance };
  }
  const next = balance + (debit ? -amount : amount);
  if (!Number.isSafeInteger(next) || next < 0) throw new RangeError('gm_balance_out_of_range');

  const inserted = await client.query(
    `INSERT INTO gm_ledger(account_id,idempotency_key,entry_type,amount,balance_after,reference_type,reference_id,description)
     VALUES($1,$2,$3,$4,$5,$6,$7,$8)
     ON CONFLICT(account_id,idempotency_key) DO NOTHING
     RETURNING id,entry_type,amount,balance_after`,
    [accountId, idempotencyKey, entryType, amount, next, referenceType, referenceId, description.trim()]
  );
  if (!inserted.rowCount) {
    const current = await client.query('SELECT balance FROM gm_accounts WHERE account_id=$1', [accountId]);
    const duplicate = await client.query(
      'SELECT id,entry_type,amount,balance_after FROM gm_ledger WHERE account_id=$1 AND idempotency_key=$2',
      [accountId, idempotencyKey]
    );
    return { replayed: true, entry: duplicate.rows[0], balance: Number(current.rows[0].balance) };
  }
  await client.query('UPDATE gm_accounts SET balance=$2,updated_at=now() WHERE account_id=$1', [accountId, next]);
  return { replayed: false, entry: inserted.rows[0], balance: next };
}

export function creditGm(client, input) {
  return applyGmEntry(client, { ...input, entryType: input.entryType || 'credit' });
}
export function debitGm(client, input) {
  return applyGmEntry(client, { ...input, entryType: 'debit' });
}
