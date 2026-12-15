import test from 'node:test';
import assert from 'node:assert/strict';
import { rosterDigest, evaluateCompetitiveSave } from '../src/competitive-save-policy.mjs';

const players = [
  { id: 'p2', overall: 82, position: 'MF' },
  { id: 'p1', overall: 91, position: 'FW' }
];
const digest = rosterDigest(players);
const baseline = { roster_version: '2026.12', roster_sha256: digest, active: true };

test('roster digest is stable regardless of input ordering', () => {
  assert.equal(rosterDigest(players), rosterDigest([...players].reverse()));
});
test('duplicate player IDs and invalid ratings are rejected', () => {
  assert.throws(() => rosterDigest([players[0], players[0]]), /duplicate/);
  assert.throws(() => rosterDigest([{ id: 'x', overall: 120, position: 'FW' }]), /invalid/);
});
test('matching active server baseline is eligible', () => {
  assert.deepEqual(evaluateCompetitiveSave({ rosterVersion: '2026.12', submittedDigest: digest, baseline, playerEditorUsed: false, serverVerifiedRoster: true }), { eligible: true, reason: 'verified_roster_match' });
});
test('edited, changed, or unknown roster fails closed', () => {
  assert.equal(evaluateCompetitiveSave({ rosterVersion: '2026.12', submittedDigest: digest, baseline, playerEditorUsed: true }).eligible, false);
  assert.equal(evaluateCompetitiveSave({ rosterVersion: '2026.12', submittedDigest: '0'.repeat(64), baseline, playerEditorUsed: false, serverVerifiedRoster: true }).reason, 'roster_mismatch');
  assert.equal(evaluateCompetitiveSave({ rosterVersion: 'unknown', submittedDigest: digest, baseline, playerEditorUsed: false, serverVerifiedRoster: true }).reason, 'baseline_unavailable');
});
test('inactive baseline is never accepted', () => {
  assert.equal(evaluateCompetitiveSave({ rosterVersion: '2026.12', submittedDigest: digest, baseline: { ...baseline, active: false }, playerEditorUsed: false, serverVerifiedRoster: true }).eligible, false);
});

test('client digest cannot grant eligibility without trusted server save verification', () => {
  assert.deepEqual(evaluateCompetitiveSave({ rosterVersion: '2026.12', submittedDigest: digest, baseline, playerEditorUsed: false }), { eligible: false, reason: 'server_verification_unavailable' });
});
test('trusted server verification is required even when digest matches', () => {
  assert.deepEqual(evaluateCompetitiveSave({ rosterVersion: '2026.12', submittedDigest: digest, baseline, playerEditorUsed: false, serverVerifiedRoster: true }), { eligible: true, reason: 'verified_roster_match' });
});
