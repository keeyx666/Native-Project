import { createHash, timingSafeEqual } from 'node:crypto';

const HEX_256 = /^[0-9a-f]{64}$/;

/** Stable digest for the server-approved player roster snapshot. */
export function rosterDigest(players) {
  if (!Array.isArray(players) || players.length === 0 || players.length > 10000) {
    throw new TypeError('players must be a non-empty bounded array');
  }
  const normalized = players.map((p) => {
    if (!p || typeof p !== 'object' || Array.isArray(p)) throw new TypeError('invalid player');
    const id = String(p.id ?? '');
    const overall = Number(p.overall);
    const position = String(p.position ?? '');
    if (!id || id.length > 128 || !Number.isInteger(overall) || overall < 1 || overall > 99 || !position || position.length > 16) {
      throw new TypeError('invalid player identity or rating');
    }
    return { id, overall, position };
  }).sort((a, b) => a.id.localeCompare(b.id));
  for (let i = 1; i < normalized.length; i++) if (normalized[i - 1].id === normalized[i].id) throw new TypeError('duplicate player id');
  return createHash('sha256').update(JSON.stringify(normalized), 'utf8').digest('hex');
}

/** Fail closed unless the save is unedited and exactly matches an active server baseline. */
export function evaluateCompetitiveSave({ rosterVersion, submittedDigest, baseline, playerEditorUsed, serverVerifiedRoster = false }) {
  if (playerEditorUsed === true) return { eligible: false, reason: 'player_editor_used' };
  // A client-provided digest is not proof that the submitted save contains that roster.
  // Eligibility remains fail-closed until a trusted server parser verifies the save payload.
  if (serverVerifiedRoster !== true) return { eligible: false, reason: 'server_verification_unavailable' };
  if (typeof rosterVersion !== 'string' || rosterVersion.length < 1 || rosterVersion.length > 64) return { eligible: false, reason: 'invalid_roster_version' };
  if (typeof submittedDigest !== 'string' || !HEX_256.test(submittedDigest)) return { eligible: false, reason: 'invalid_roster_digest' };
  if (!baseline || baseline.active !== true || baseline.roster_version !== rosterVersion || typeof baseline.roster_sha256 !== 'string' || !HEX_256.test(baseline.roster_sha256)) {
    return { eligible: false, reason: 'baseline_unavailable' };
  }
  const a = Buffer.from(submittedDigest, 'hex');
  const b = Buffer.from(baseline.roster_sha256, 'hex');
  return timingSafeEqual(a, b)
    ? { eligible: true, reason: 'verified_roster_match' }
    : { eligible: false, reason: 'roster_mismatch' };
}
