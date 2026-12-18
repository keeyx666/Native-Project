import { createHmac, timingSafeEqual } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import pg from 'pg';

const [manifestPath] = process.argv.slice(2);
if (!manifestPath) throw new Error('Usage: CATALOG_IMPORT_HMAC_SECRET=... DATABASE_URL=... node src/official-catalog-import.mjs <signed-manifest.json>');
const secret = process.env.CATALOG_IMPORT_HMAC_SECRET || '';
if (Buffer.byteLength(secret) < 32) throw new Error('CATALOG_IMPORT_HMAC_SECRET must be at least 32 bytes');
if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');
const envelope = JSON.parse(await readFile(manifestPath, 'utf8'));
const { payload, signature } = envelope || {};
if (!payload || typeof signature !== 'string') throw new Error('Invalid signed catalog envelope');
const canonical = JSON.stringify(payload);
const expected = createHmac('sha256', secret).update(canonical).digest();
let supplied;
try { supplied = Buffer.from(signature, 'hex'); } catch { throw new Error('Invalid signature'); }
if (supplied.length !== expected.length || !timingSafeEqual(supplied, expected)) throw new Error('Catalog signature verification failed');
if (typeof payload.version !== 'string' || !/^[A-Za-z0-9._-]{1,64}$/.test(payload.version)) throw new Error('Invalid catalog version');
if (!Array.isArray(payload.players) || payload.players.length < 1 || payload.players.length > 100000) throw new Error('Invalid player list size');
const seen = new Set();
for (const p of payload.players) {
  if (!p || typeof p.card_id !== 'string' || !/^[A-Za-z0-9._:-]{1,160}$/.test(p.card_id) || typeof p.serial_id !== 'string' || !/^\d{1,20}$/.test(p.serial_id)) throw new Error('Invalid player identity');
  if (!p.player_data || typeof p.player_data !== 'object' || Array.isArray(p.player_data)) throw new Error('Missing canonical player_data');
  if (typeof p.source_ref !== 'string' || !p.source_ref.trim() || p.source_ref.length > 160) throw new Error('Missing official source_ref');
  const source = p.source || 'approved_import';
  if (!['official_roster', 'licensed_feed', 'approved_import'].includes(source)) throw new Error('Invalid catalog source');
  const k = `${p.card_id}:${p.serial_id}`; if (seen.has(k)) throw new Error('Duplicate player identity'); seen.add(k);
}
const pool = new pg.Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.PGSSLMODE === 'disable' ? false : { rejectUnauthorized: true } });
const c = await pool.connect();
try {
  await c.query('BEGIN');
  await c.query('UPDATE player_identity_catalog SET active=false');
  await c.query('UPDATE competitive_player_baselines SET active=false');
  for (const p of payload.players) {
    const source = p.source || 'approved_import';
    await c.query(`INSERT INTO player_identity_catalog(catalog_version,card_id,serial_id,source,source_ref,active) VALUES($1,$2,$3,$4,$5,true) ON CONFLICT(catalog_version,card_id,serial_id) DO UPDATE SET source=EXCLUDED.source,source_ref=EXCLUDED.source_ref,active=true`, [payload.version,p.card_id,p.serial_id,source,p.source_ref]);
    await c.query(`INSERT INTO competitive_player_baselines(catalog_version,card_id,serial_id,player_data,active,source_ref) VALUES($1,$2,$3,$4::jsonb,true,$5) ON CONFLICT(catalog_version,card_id,serial_id) DO UPDATE SET player_data=EXCLUDED.player_data,active=true,source_ref=EXCLUDED.source_ref`, [payload.version,p.card_id,p.serial_id,JSON.stringify(p.player_data),p.source_ref]);
  }
  await c.query('COMMIT');
  process.stdout.write(JSON.stringify({ imported: payload.players.length, version: payload.version }) + '\n');
} catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); await pool.end(); }
