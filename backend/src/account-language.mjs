// The account comes exclusively from the verified session.
export async function syncLanguage(db, accountId, input) {
  if (!accountId || !['system', 'id', 'en'].includes(input?.language)
      || typeof input.replace !== 'boolean') return null;
  // A new device seeds an unset preference but cannot overwrite an existing one.
  const result = await db.query(
    `UPDATE accounts SET app_language = CASE WHEN $3 THEN $2::text
      ELSE COALESCE(app_language, $2::text) END WHERE id = $1 RETURNING app_language`,
    [accountId, input.language, input.replace]);
  return result.rows[0]?.app_language ?? null;
}
