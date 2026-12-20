import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const migrations = new URL('../migrations/', import.meta.url);
const cases = [
  ['020_online_leagues.sql', ['created_by UUID REFERENCES accounts(id)', 'account_id UUID NOT NULL REFERENCES accounts(id)', 'home_account UUID NOT NULL REFERENCES accounts(id)', 'away_account UUID NOT NULL REFERENCES accounts(id)']],
  ['022_online_league_movements.sql', ['account_id UUID NOT NULL REFERENCES accounts(id)']],
  ['024_online_league_rewards_stats.sql', ['account_id UUID NOT NULL REFERENCES accounts(id)', 'account_id UUID PRIMARY KEY REFERENCES accounts(id)']],
  ['026_online_player_transfers.sql', ['from_account UUID NOT NULL REFERENCES accounts(id)', 'to_account UUID NOT NULL REFERENCES accounts(id)']],
  ['027_online_transfer_offers.sql', ['from_account UUID NOT NULL REFERENCES accounts(id)', 'to_account UUID NOT NULL REFERENCES accounts(id)']],
  ['028_online_transfer_finances.sql', ['account_id UUID NOT NULL REFERENCES accounts(id)']],
  ['029_online_player_contracts.sql', ['account_id UUID NOT NULL REFERENCES accounts(id)']],
  ['030_push_device_tokens.sql', ['account_id UUID NOT NULL REFERENCES accounts(id)']],
  ['031_online_european_qualifications.sql', ['account_id UUID NOT NULL REFERENCES accounts(id)']]
];

for (const [file, expected] of cases) {
  test(file + ' uses UUID for account foreign keys', async () => {
    const sql = await readFile(new URL(file, migrations), 'utf8');
    for (const fragment of expected) assert.ok(sql.includes(fragment), fragment);
    assert.doesNotMatch(sql, /(?:account_id|created_by|home_account|away_account|from_account|to_account) BIGINT[^\\n]*REFERENCES accounts\\(id\\)/);
  });
}

test('career identity BIGINT fields remain outside account foreign-key remediation', async () => {
  for (const file of ['016_player_identity_catalog.sql', '017_career_identity_events.sql']) {
    const sql = await readFile(new URL(file, migrations), 'utf8');
    assert.match(sql, /account_id BIGINT NOT NULL/);
    assert.doesNotMatch(sql, /account_id BIGINT NOT NULL REFERENCES accounts\\(id\\)/);
  }
});
