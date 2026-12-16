import test from 'node:test';
import assert from 'node:assert/strict';
import { parsePromo, applyPromo } from '../src/promo-sync.mjs';

test('promo.json skema 2 berlaku untuk semua paket', async () => {
  const p = parsePromo({ schema: 2, active: true, start_ms: 1000, end_ms: 2000, discount: 20 });
  assert.equal(p.discount, 20);
  const calls = [];
  await applyPromo({ query: async (sql, args) => { calls.push({ sql, args }); } }, p);
  assert.match(calls[0].sql, /SELECT plan_id,\$1,true,\$2,\$3,now\(\) FROM vip_catalog/);
  assert.deepEqual(calls[0].args[0], 20);
});

test('promo mati mematikan semua diskon', async () => {
  const calls = [];
  await applyPromo({ query: async (sql) => { calls.push(sql); } }, parsePromo({ active: false }));
  assert.match(calls[0], /SET enabled=false/);
});

test('promo tidak sah ditolak', () => {
  assert.equal(parsePromo({ active: true, start_ms: 1000, end_ms: 2000, discount: 95 }), null);
  assert.equal(parsePromo({ active: true, start_ms: 2000, end_ms: 1000, discount: 20 }), null);
  assert.equal(parsePromo('x'), null);
  assert.equal(parsePromo({ active: true, start_ms: 1000, end_ms: 2000, price: 12000, normal: 15000 }).discount, 20);
});
