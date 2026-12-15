import test from 'node:test';
import assert from 'node:assert/strict';
import { recordCareerIdentityEvent } from '../src/career-identity-ledger.mjs';

test('refuses client-like event without server verification', async () => {
  let called = false;
  const db = { query: async () => { called = true; return { rowCount: 1, rows: [{ id: 1 }] }; } };
  const r = await recordCareerIdentityEvent(db, { accountId: 1, careerId: 'career-1', cardId: 'newgen-1', serialId: '9', origin: 'newgen', eventRef: 'evt-1' });
  assert.equal(r.reason, 'career_event_not_verified'); assert.equal(called, false);
});
test('records only a server-verified career event and stores evidence digest', async () => {
  let args;
  const db = { query: async (_sql, values) => { args = values; return { rowCount: 1, rows: [{ id: 7 }] }; } };
  const r = await recordCareerIdentityEvent(db, { accountId: 2, careerId: 'career-2', cardId: 'newgen-2', serialId: '10', origin: 'youth_academy', eventRef: 'evt-2', verifiedEvent: { verified: true, canonicalEvent: '{"type":"academy_promotion"}' } });
  assert.equal(r.recorded, true); assert.equal(args[0], 2); assert.match(args[6], /^[a-f0-9]{64}$/);
});
test('rejects duplicate event conflict without claiming success', async () => {
  const db = { query: async () => ({ rowCount: 0, rows: [] }) };
  const r = await recordCareerIdentityEvent(db, { accountId: 1, careerId: 'c', cardId: 'n', serialId: '1', origin: 'newgen', eventRef: 'e', verifiedEvent: { verified: true, canonicalEvent: 'event' } });
  assert.equal(r.reason, 'career_event_conflict');
});
