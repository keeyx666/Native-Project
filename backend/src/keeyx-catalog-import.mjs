import { createHmac, timingSafeEqual } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import pg from 'pg';
import { toKeeyXCatalogRecord } from './keeyx-catalog-mapper.mjs';

const [manifestPath] = process.argv.slice(2);
if (!manifestPath) throw new Error('Usage: CATALOG_IMPORT_HMAC_SECRET=... DATABASE_URL=... node src/keeyx-catalog-import.mjs <signed-keeyx-manifest.json>');
const secret = process.env.CATALOG_IMPORT_HMAC_SECRET || '';
if (Buffer.byteLength(secret) < 32) throw new Error('CATALOG_IMPORT_HMAC_SECRET must be at least 32 bytes');
if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');

const envelope = JSON.parse(await readFile(manifestPath, 'utf8'));
const { payload, signature } = envelope || {};
if (!payload || typeof signature !== 'string') throw new Error('Invalid signed catalogue envelope');
if (payload.schema !== 'keeyx-v1') throw new Error('Unsupported catalogue schema');
const expected = createHmac('sha256', secret).update(JSON.stringify(payload)).digest();
const supplied = Buffer.from(signature, 'hex');
if (supplied.length !== expected.length || !timingSafeEqual(supplied, expected)) {
  throw new Error('Catalogue signature verification failed');
}
if (typeof payload.version !== 'string' || !/^[A-Za-z0-9._-]{1,64}$/.test(payload.version)) {
  throw new Error('Invalid catalogue version');
}
if (!Array.isArray(payload.players) || payload.players.length < 1 || payload.players.length > 100000) {
  throw new Error('Invalid player list size');
}

const seen = new Set();
const records = payload.players.map(record => {
  const mapped = toKeeyXCatalogRecord(record, {
    source: record.source,
    sourceRef: record.source_ref
  });
  if (!mapped.ok) throw new Error(`Invalid player record: ${mapped.reason}`);
  const row = mapped.catalog_record;
  const key = `${row.card_id}:${row.serial_id}`;
  if (seen.has(key)) throw new Error('Duplicate card/player identity in catalogue');
  seen.add(key);
  return row;
});

const pool = new pg.Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: process.env.PGSSLMODE === 'disable' ? false : { rejectUnauthorized: true }
});
const client = await pool.connect();
try {
  await client.query('BEGIN');
  await client.query('UPDATE player_identity_catalog SET active=false');
  await client.query('UPDATE competitive_player_baselines SET active=false');
  for (const row of records) {
    await client.query(
      `INSERT INTO player_identity_catalog(catalog_version,card_id,serial_id,source,source_ref,active)
       VALUES($1,$2,$3,$4,$5,true)
       ON CONFLICT(catalog_version,card_id,serial_id)
       DO UPDATE SET source=EXCLUDED.source,source_ref=EXCLUDED.source_ref,active=true`,
      [payload.version, row.card_id, row.serial_id, row.source, row.source_ref]
    );
    await client.query(
      `INSERT INTO competitive_player_baselines(catalog_version,card_id,serial_id,player_data,active,source_ref)
       VALUES($1,$2,$3,$4::jsonb,true,$5)
       ON CONFLICT(catalog_version,card_id,serial_id)
       DO UPDATE SET player_data=EXCLUDED.player_data,active=true,source_ref=EXCLUDED.source_ref`,
      [payload.version, row.card_id, row.serial_id, JSON.stringify(row.player_data), row.source_ref]
    );
  }
  await client.query('COMMIT');
  process.stdout.write(JSON.stringify({ imported: records.length, version: payload.version, schema: 'keeyx-v1' }) + '\\n');
} catch (error) {
  await client.query('ROLLBACK');
  throw error;
} finally {
  client.release();
  await pool.end();
}
