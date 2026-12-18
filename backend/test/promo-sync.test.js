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

import { promoFromRows, promoHeaders, startPromoSync } from '../src/promo-sync.mjs';

test('promoFromRows: tanpa baris = promo mati; diskon terkecil dan jendela irisan', () => {
  const now = new Date('2026-01-01T00:00:00Z');
  assert.equal(promoFromRows([], now).active, false);
  const r = promoFromRows([
    { discount_percent: 30, starts_at: '2025-12-01T00:00:00Z', ends_at: '2026-02-01T00:00:00Z' },
    { discount_percent: 20, starts_at: '2025-12-10T00:00:00Z', ends_at: '2026-01-20T00:00:00Z' }], now);
  assert.equal(r.active, true); assert.equal(r.discount, 20);
  assert.equal(r.start_ms, Date.parse('2025-12-10T00:00:00Z')); assert.equal(r.end_ms, Date.parse('2026-01-20T00:00:00Z'));
  assert.equal(promoFromRows([{ discount_percent: 20, starts_at: '2025-01-01T00:00:00Z', ends_at: '2025-02-01T00:00:00Z' }], now).active, false);
});

test('token promo hanya dikirim ke raw.githubusercontent.com', () => {
  assert.equal(promoHeaders('https://raw.githubusercontent.com/u/r/main/promo/promo.json', 'tok').Authorization, 'token tok');
  assert.equal(promoHeaders('https://example.com/promo.json', 'tok').Authorization, undefined);
  assert.equal(promoHeaders('https://raw.githubusercontent.com/u/r/main/promo/promo.json', '').Authorization, undefined);
});

test('startPromoSync mengirim token ke fetch untuk repo privat', async () => {
  let seen;
  const fetchImpl = async (u, o) => { seen = o.headers; return { ok: false, status: 404, text: async () => '' }; };
  const timer = startPromoSync({ query: async () => {} }, 'https://raw.githubusercontent.com/u/r/main/promo/promo.json', fetchImpl, 'tok');
  await new Promise(r => setTimeout(r, 20)); clearInterval(timer);
  assert.equal(seen.Authorization, 'token tok');
});
