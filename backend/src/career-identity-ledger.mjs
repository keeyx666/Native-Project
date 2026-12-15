import { createHash } from 'node:crypto';
const ID_RE = /^[A-Za-z0-9._:-]{1,160}$/;
const SERIAL_RE = /^\d{1,20}$/;
const ORIGINS = new Set(['newgen','youth_academy','regenerated']);

/** Server-side only: call after a career event has been validated by trusted game rules. */
export async function recordCareerIdentityEvent(db, { accountId, careerId, cardId, serialId, origin, eventRef, verifiedEvent }) {
  if (!Number.isSafeInteger(Number(accountId)) || Number(accountId) <= 0 || typeof careerId !== 'string' || !/^[A-Za-z0-9._:-]{1,128}$/.test(careerId) || !ID_RE.test(String(cardId)) || !SERIAL_RE.test(String(serialId)) || !ORIGINS.has(origin) || typeof eventRef !== 'string' || !/^[A-Za-z0-9._:-]{1,160}$/.test(eventRef) || !verifiedEvent || verifiedEvent.verified !== true || typeof verifiedEvent.canonicalEvent !== 'string' || verifiedEvent.canonicalEvent.length > 8192) {
    return { recorded: false, reason: 'career_event_not_verified' };
  }
  const evidence = createHash('sha256').update(verifiedEvent.canonicalEvent, 'utf8').digest('hex');
  try {
    const q = await db.query(`INSERT INTO career_identity_events(account_id,career_id,card_id,serial_id,origin,event_ref,evidence_sha256)
      VALUES($1,$2,$3,$4,$5,$6,$7) ON CONFLICT DO NOTHING RETURNING id`, [Number(accountId),careerId,cardId,serialId,origin,eventRef,evidence]);
    if (!q.rowCount) return { recorded: false, reason: 'career_event_conflict' };
    return { recorded: true, id: q.rows[0].id, evidenceSha256: evidence };
  } catch (e) { throw e; }
}
