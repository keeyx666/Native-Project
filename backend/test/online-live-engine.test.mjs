import test from 'node:test';
import assert from 'node:assert/strict';
import {
  createOnlineMatchAttestation,
  simulateOnlineLiveMatch,
  verifyOnlineMatchAttestation
} from '../src/online-live-engine.mjs';

const groups = ['GK','DF','DF','DF','DF','MF','MF','MF','FW','FW','FW'];
const benchGroups = ['GK','DF','DF','DF','MF','MF','MF','MF','FW','FW','FW','FW','MF'];
const makeTeam = (prefix, clubId, ca, formation, style) => ({
  version: 2,
  club: prefix === 'h:' ? 'Home' : 'Away',
  clubId,
  nonce: prefix === 'h:' ? 123456789 : 987654321,
  xi: groups.map((g, index) => ({ k: 'p' + index, g, ca, n: prefix + index })),
  bench: benchGroups.map((g, index) => ({ k: 'b' + index, g, ca, n: prefix + 'b' + index })),
  t: { f: formation, s: style, c: 0, fit: 1, subs: [] }
});
const makeMatch = () => ({
  id: '123e4567-e89b-12d3-a456-426614174000',
  home_team: makeTeam('h:', 1, 120, '4-3-3', 'Seimbang'),
  away_team: makeTeam('a:', 2, 110, '5-3-2', 'Bertahan'),
  live: true
});
const goldenEvents = () => [
  { id: '1', minute: 8, side: 0, kind: 'T', payload: { formation: '4-4-2', style: 'Menyerang' } },
  { id: '2', minute: 30, side: 1, kind: 'S', payload: { out: 'p8', in: 'b8', g: 'FW', ca: 110, n: 'a:b8' } },
  { id: '3', minute: 55, side: 0, kind: 'T', payload: { formation: '3-5-2', style: 'Bertahan' } },
  { id: '4', minute: 70, side: 1, kind: 'T', payload: { formation: '4-2-3-1', style: 'Serang balik' } }
];

test('server LiveEngine matches the Java golden vector exactly', () => {
  const result = simulateOnlineLiveMatch(makeMatch(), goldenEvents());
  assert.equal(result.engine_version, 'keeyx-live-poisson-v1');
  assert.equal(result.seed, '6622148385680841576');
  assert.equal(result.home_score, 2);
  assert.equal(result.away_score, 1);
  assert.deepEqual(result.goals, [
    { s: 1, m: 31, p: 'p6', a: null },
    { s: 0, m: 40, p: 'p1', a: 'p6' },
    { s: 0, m: 79, p: 'p8', a: 'p7' }
  ]);
});

test('same immutable match snapshot and event log always produce the same result', () => {
  const match = makeMatch(), events = goldenEvents();
  assert.deepEqual(simulateOnlineLiveMatch(match, events), simulateOnlineLiveMatch(match, events));
});

test('rejects incomplete or duplicate server-canonical rosters', () => {
  const match = makeMatch();
  match.home_team.bench.pop();
  assert.throws(() => simulateOnlineLiveMatch(match, []), /invalid_match_roster/);
  const duplicate = makeMatch();
  duplicate.away_team.bench[0].k = duplicate.away_team.xi[0].k;
  assert.throws(() => simulateOnlineLiveMatch(duplicate, []), /duplicate_match_roster_player/);
});

test('rejects malformed, reordered, or forged live event records', () => {
  const match = makeMatch();
  assert.throws(() => simulateOnlineLiveMatch(match, [
    { id: '2', minute: 10, side: 0, kind: 'T', payload: { formation: '4-4-2', style: 'Menyerang' } },
    { id: '1', minute: 11, side: 0, kind: 'T', payload: { formation: '4-4-2', style: 'Menyerang' } }
  ]), /invalid_live_event_sequence/);
  assert.throws(() => simulateOnlineLiveMatch(match, [
    { id: '1', minute: 10, side: 0, kind: 'T', payload: { formation: '9-9-9', style: 'Menyerang' } }
  ]), /invalid_live_tactic_event/);
  assert.throws(() => simulateOnlineLiveMatch(match, [
    { id: '1', minute: 10, side: 0, kind: 'S', payload: { out: 'p1', in: 'b0', g: 'FW', ca: 120, n: 'forged' } }
  ]), /non_canonical_live_substitution/);
});

test('signed result attestation binds match, roster snapshot, event log and score', () => {
  const match = makeMatch(), events = goldenEvents(), result = simulateOnlineLiveMatch(match, events);
  const key = Buffer.alloc(32, 0x5a);
  const signingKeyId = 'online-result-hmac-2026-12';
  const attestation = createOnlineMatchAttestation({
    matchId: match.id, match, eventRows: events, result, signingKey: key, signingKeyId
  });
  assert.equal(attestation.signatureAlgorithm, 'HMAC-SHA256');
  assert.equal(attestation.signatureKeyId, signingKeyId);
  assert.ok(attestation.payloadCanonical.includes('"signature_key_id":"' + signingKeyId + '"'));
  assert.equal(attestation.homeScore, 2);
  assert.equal(attestation.awayScore, 1);
  assert.equal(attestation.resultSha256.length, 64);
  assert.equal(verifyOnlineMatchAttestation(attestation, key), true);
  assert.equal(verifyOnlineMatchAttestation(attestation, key, signingKeyId), true);
  assert.equal(verifyOnlineMatchAttestation(attestation, key, 'another-key-id'), false);
  const retainedOldKeyring = new Map([[attestation.signatureKeyId, key]]);
  assert.equal(verifyOnlineMatchAttestation(attestation, retainedOldKeyring.get(attestation.signatureKeyId)), true);
  assert.equal(verifyOnlineMatchAttestation(attestation, Buffer.alloc(32, 0x6b)), false);
  assert.equal(verifyOnlineMatchAttestation({ ...attestation, payloadCanonical: attestation.payloadCanonical + ' ' }, key), false);
});
