export const GLOBAL_CHAT_ROOMS = Object.freeze(["global", "indonesia"]);

export function normalizeChatRoom(value) {
  return GLOBAL_CHAT_ROOMS.includes(value) ? value : null;
}

export function normalizeChatBody(value) {
  if (typeof value !== "string") return null;
  const body = value.replace(/\r\n?/g, "\n").trim();
  if (!body || body.length > 500 || /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/u.test(body)) return null;
  return body;
}

export function normalizeChatReport(value) {
  const allowed = new Set(["spam", "harassment", "hate", "inappropriate", "other"]);
  if (typeof value !== "string") return null;
  const reason = value.trim().toLowerCase();
  return allowed.has(reason) ? reason : null;
}

export function isChatAccountId(value) {
  return typeof value === "string"
    && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
}

export async function reviewChatReport(pool,auditAdmin,adminId,reportId,input) {
  if(!input || typeof input!=='object' || Array.isArray(input))
    return {code:400, payload:{error:'invalid_moderation_action'}};
  const action=input.action ?? 'resolve';
  const duration=input.mute_minutes ?? 0;
  const muteMinutes=typeof duration==='string' && /^\d+$/.test(duration) ? Number(duration) : duration;
  if(!['resolve','dismiss','remove'].includes(action)
    || (action==='dismiss' && muteMinutes!==0)
    || !Number.isInteger(muteMinutes)||muteMinutes<0||muteMinutes>10080)
    return {code:400, payload:{error:'invalid_moderation_action'}};
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    const report=await client.query(`SELECT r.id,r.status,m.account_id AS message_account_id
      FROM global_chat_reports r JOIN global_chat_messages m ON m.id=r.message_id
      WHERE r.id=$1 FOR UPDATE OF r,m`,[reportId]);
    if(!report.rowCount) { await client.query('ROLLBACK'); return {code:404, payload:{error:'chat_report_not_found'}}; }
    // A retry after commit must not extend a mute or overturn the original decision.
    if(!['open','reviewing'].includes(report.rows[0].status)) {
      await client.query('ROLLBACK');
      return {code:409, payload:{error:'chat_report_already_reviewed'}};
    }
    const status=action==='dismiss'?'dismissed':'resolved';
    await client.query('UPDATE global_chat_reports SET status=$2 WHERE id=$1',[reportId,status]);
    if(action==='remove') await client.query('UPDATE global_chat_messages SET deleted_at=COALESCE(deleted_at,now()) WHERE id=(SELECT message_id FROM global_chat_reports WHERE id=$1)',[reportId]);
    if(muteMinutes>0) await client.query(`INSERT INTO global_chat_mutes(account_id,muted_until,reason)
      VALUES($1,now()+($2 * interval '1 minute'),'admin_moderation')
      ON CONFLICT(account_id) DO UPDATE SET muted_until=GREATEST(global_chat_mutes.muted_until,EXCLUDED.muted_until),
      reason='admin_moderation',created_at=now()`,[report.rows[0].message_account_id,muteMinutes]);
    await auditAdmin(adminId,'chat.report.reviewed','global_chat_reports',String(reportId),
      {action,mute_minutes:muteMinutes,previous_status:report.rows[0].status,status},client);
    await client.query('COMMIT');
    return {code:200, payload:{reviewed:true,status,removed:action==='remove',muted_minutes:muteMinutes}};
  } catch(error) {
    await client.query('ROLLBACK');
    throw error;
  } finally { client.release(); }
}
