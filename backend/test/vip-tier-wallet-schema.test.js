import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const migration = await readFile(new URL('../migrations/037_vip_tiers_kxp_wallet.sql', import.meta.url), 'utf8');
const runner = await readFile(new URL('../src/migrate.js', import.meta.url), 'utf8');
const server = await readFile(new URL('../src/server.js', import.meta.url), 'utf8');

test('VIP tier migration keeps legacy IDR wallet separate from KXP', () => {
  assert.match(migration, /CREATE TABLE IF NOT EXISTS vip_tier_catalog/);
  assert.match(migration, /CREATE TABLE IF NOT EXISTS kxp_wallet_accounts/);
  assert.match(migration, /CREATE TABLE IF NOT EXISTS kxp_wallet_ledger/);
  assert.match(migration, /CHECK \(currency = 'IDR'\)/);
  assert.match(migration, /ADD COLUMN IF NOT EXISTS vip_tier TEXT/);
  assert.match(migration, /ON CONFLICT\(plan_id\) DO NOTHING/);
});

test('VIP tier catalog seeds only the five proposed server-owned products', () => {
  for (const id of ['silver-30d','gold-30d','ultimate-30d','gold-90d','ultimate-365d']) {
    assert.ok(migration.includes(`'${id}'`), `missing product ${id}`);
  }
  assert.match(migration, /\('silver-30d','silver',30,15000,'IDR'\)/);
  assert.match(migration, /\('gold-30d','gold',30,25000,'IDR'\)/);
  assert.match(migration, /\('ultimate-30d','ultimate',30,40000,'IDR'\)/);
  assert.match(migration, /\('gold-90d','gold',90,65000,'IDR'\)/);
  assert.match(migration, /\('ultimate-365d','ultimate',365,299000,'IDR'\)/);
});

test('migration runner applies VIP tier and KXP schema after existing migrations', () => {
  assert.ok(runner.includes("'036_online_initial_squad_selection.sql'"));
  assert.ok(runner.includes("'037_vip_tiers_kxp_wallet.sql'"));
});

test('tiered checkout is server-priced and entitlement signs the VIP tier', () => {
  assert.ok(server.includes("req.url === '/v1/payments/vip-tiers'"));
  assert.ok(server.includes("FROM vip_tier_catalog WHERE plan_id=$1 AND enabled=true"));
  assert.ok(server.includes("INSERT INTO payment_orders(account_id,plan_id,amount,currency,status,provider,vip_tier)"));
  assert.ok(server.includes("keeyx-vip-v2\\n"));
  assert.ok(server.includes("tier_signature"));
  assert.ok(server.includes("function effectiveVipTier"));
});
