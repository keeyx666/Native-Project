import test from 'node:test';
import assert from 'node:assert/strict';
import { simulateOnlineMatch } from '../src/online-match-engine.mjs';

const starterGroups = ['GK','DF','DF','DF','DF','MF','MF','MF','FW','FW','FW'];
const benchGroups = ['GK','DF','DF','DF','MF','MF','MF','MF','FW','FW','FW','FW','MF'];
function makeTeam(prefix, clubId, ca, benchCa, nonce, formation, style, substitutions = []) {
  return {
    version: 2,
    model: 'keeyx-poisson-v1',
    club: prefix === 'h:' ? 'Home' : 'Away',
    clubId,
    nonce,
    xi: starterGroups.map((group, i) => ({ k: 'p' + i, g: group, ca, n: prefix + 'Pemain ' + i })),
    bench: benchGroups.map((group, i) => ({ k: 'b' + i, g: group, ca: benchCa, n: prefix + 'Cadangan ' + i })),
    t: { f: formation, s: style, c: 0, fit: 1, subs: substitutions }
  };
}
function goldenMatch() {
  const home = makeTeam('h:', 1, 120, 95, 123456789, '4-4-2', 'Menyerang', [
    { m: 60, out: 'p6', in: { k: 'b8', g: 'FW', ca: 95, n: 'h:Cadangan 8' } }
  ]);
  const away = makeTeam('a:', 2, 110, 90, 987654321, '5-3-2', 'Bertahan');
  return { home_team: home, away_team: away };
}

test('non-Live server simulation matches the Java LocalMatch/MatchEngine golden vector', () => {
  const result = simulateOnlineMatch(goldenMatch());
  assert.equal(result.engine_version, 'keeyx-poisson-v1');
  assert.equal(result.seed, '6622148385680841576');
  assert.equal(result.home_score, 1);
  assert.equal(result.away_score, 2);
  assert.ok(Math.abs(result.home_xg - 1.532124576198) < 1e-12);
  assert.ok(Math.abs(result.away_xg - 1.187291993088) < 1e-12);
  assert.deepEqual(result.goals, [
    { s: 0, m: 4, p: 'p8', a: 'p4' },
    { s: 1, m: 44, p: 'p6', a: 'p8' },
    { s: 1, m: 75, p: 'p7', a: null }
  ]);
});

test('non-Live replay is deterministic for the same server snapshot and nonce seed', () => {
  const match = goldenMatch();
  assert.deepEqual(simulateOnlineMatch(match), simulateOnlineMatch(match));
});

test('non-Live server engine rejects incomplete, duplicate or forged rosters and substitution plans', () => {
  const incomplete = goldenMatch();
  incomplete.home_team.bench.pop();
  assert.throws(() => simulateOnlineMatch(incomplete), /invalid_match_roster/);

  const duplicate = goldenMatch();
  duplicate.away_team.bench[0].k = duplicate.away_team.xi[0].k;
  assert.throws(() => simulateOnlineMatch(duplicate), /duplicate_match_roster_player/);

  const forged = goldenMatch();
  forged.home_team.t.subs[0].in.ca = 200;
  assert.throws(() => simulateOnlineMatch(forged), /non_canonical_match_substitution/);

  const chained = goldenMatch();
  chained.home_team.t.subs.push({
    m: 80, out: 'b8', in: { k: 'b9', g: 'FW', ca: 95, n: 'h:Cadangan 9' }
  });
  assert.throws(() => simulateOnlineMatch(chained), /invalid_match_substitution_plan/,
    'Android LocalMatch only permits outgoing players from the original starting XI');
});

test('non-Live server engine rejects missing or unsafe nonce seeds', () => {
  const missing = goldenMatch();
  delete missing.home_team.nonce;
  assert.throws(() => simulateOnlineMatch(missing), /invalid_match_seed/);
  const unsafe = goldenMatch();
  unsafe.away_team.nonce = Number.MAX_SAFE_INTEGER + 1;
  assert.throws(() => simulateOnlineMatch(unsafe), /invalid_match_seed/);
});
