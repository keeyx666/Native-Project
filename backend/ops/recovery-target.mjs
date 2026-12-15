export function assertRecoveryTarget(sourceUrl, recoveryUrl) {
  if (!sourceUrl || !recoveryUrl) throw new Error('DATABASE_URL and RECOVERY_DATABASE_URL are required');
  let source, recovery;
  try { source = new URL(sourceUrl); recovery = new URL(recoveryUrl); } catch { throw new Error('Database URLs must be valid PostgreSQL URLs'); }
  const sourceDb = decodeURIComponent(source.pathname.replace(/^\//, ''));
  const recoveryDb = decodeURIComponent(recovery.pathname.replace(/^\//, ''));
  if (!recoveryDb || source.hostname === recovery.hostname && source.port === recovery.port && sourceDb === recoveryDb) throw new Error('Recovery target must be a different database from DATABASE_URL');
  if (!['postgres:', 'postgresql:'].includes(source.protocol) || !['postgres:', 'postgresql:'].includes(recovery.protocol)) throw new Error('Only PostgreSQL database URLs are supported');
  return true;
}
