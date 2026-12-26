import { isChatAccountId } from './global-chat.mjs';

function explanation(value) {
  if (typeof value !== 'string') return null;
  const text = value.trim();
  const length = Array.from(text).length;
  return length >= 10 && length <= 500 && !/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/u.test(text) ? text : null;
}

export async function restrictions(db, account) {
  const result = await db.query(`SELECT id,reason,expires_at,appeal_status,decision_reason,
    expires_at>now() AND appeal_status IS DISTINCT FROM 'revoked' AS active
    FROM chat_restrictions WHERE account_id=$1
    ORDER BY active DESC,created_at DESC,id LIMIT 50`, [account]);
  return result.rows;
}

export async function appeal(db, account, input) {
  const reason = explanation(input?.reason);
  if (!reason || !isChatAccountId(input?.restriction_id)) return 400;
  const result = await db.query(`UPDATE chat_restrictions SET
    appeal_status='pending', appeal_reason=$3, appealed_at=now()
    WHERE id=$1 AND account_id=$2 AND expires_at>now() AND appeal_status IS NULL`,
    [input.restriction_id,account,reason]);
  return result.rowCount ? 201 : 409;
}

export async function pendingAppeals(db, reviewer) {
  const result = await db.query(`SELECT c.id,c.report_id,c.reason,c.created_at,c.expires_at,
    c.appeal_reason,c.appealed_at,m.body AS reported_message
    FROM chat_restrictions c LEFT JOIN global_chat_reports r ON r.id=c.report_id
    LEFT JOIN global_chat_messages m ON m.id=r.message_id
    WHERE c.appeal_status='pending' AND c.account_id<>$1 AND c.issued_by IS DISTINCT FROM $1
    ORDER BY c.appealed_at,c.id LIMIT 50`,[reviewer]);
  return result.rows;
}

export async function decideAppeal(pool, audit, reviewer, input) {
  const reason = explanation(input?.reason);
  if (!reason || !isChatAccountId(input?.restriction_id)
      || !['upheld','revoked'].includes(input.decision)) return 400;
  const db = await pool.connect();
  try {
    await db.query('BEGIN');
    const result = await db.query(`UPDATE chat_restrictions
      SET appeal_status=$3,reviewed_by=$2,decision_reason=$4,decided_at=now()
      WHERE id=$1 AND appeal_status='pending' AND account_id<>$2 AND issued_by IS DISTINCT FROM $2`,
      [input.restriction_id,reviewer,input.decision,reason]);
    if (!result.rowCount) {
      await db.query('ROLLBACK');
      return 409;
    }
    await audit(reviewer,'chat.appeal.reviewed','chat_restrictions',input.restriction_id,
      {decision:input.decision},db);
    await db.query('COMMIT');
    return 200;
  } catch (error) {
    await db.query('ROLLBACK');
    throw error;
  } finally { db.release(); }
}
