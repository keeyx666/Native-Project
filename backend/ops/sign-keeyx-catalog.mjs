import { createHmac } from 'node:crypto';
import { readFile, writeFile } from 'node:fs/promises';
import { toKeeyXCatalogRecord } from '../src/keeyx-catalog-mapper.mjs';

const [inputPath, outputPath] = process.argv.slice(2);
if (!inputPath || !outputPath) {
  throw new Error('Usage: CATALOG_IMPORT_HMAC_SECRET=... node ops/sign-keeyx-catalog.mjs <payload.json> <signed-manifest.json>');
}
const secret = process.env.CATALOG_IMPORT_HMAC_SECRET || '';
if (Buffer.byteLength(secret) < 32) throw new Error('CATALOG_IMPORT_HMAC_SECRET must be at least 32 bytes');

const payload = JSON.parse(await readFile(inputPath, 'utf8'));
if (payload?.schema !== 'keeyx-v1') throw new Error('Unsupported catalogue schema');
if (typeof payload.version !== 'string' || !/^[A-Za-z0-9._-]{1,64}$/.test(payload.version)) {
  throw new Error('Invalid catalogue version');
}
if (!Array.isArray(payload.players) || payload.players.length < 1 || payload.players.length > 100000) {
  throw new Error('Invalid player list size');
}
const identities = new Set();
for (const record of payload.players) {
  const mapped = toKeeyXCatalogRecord(record, { source: record?.source, sourceRef: record?.source_ref });
  if (!mapped.ok) throw new Error(`Invalid player record: ${mapped.reason}`);
  const { card_id, serial_id } = mapped.catalog_record;
  const identity = `${card_id}:${serial_id}`;
  if (identities.has(identity)) throw new Error('Duplicate card/player identity in catalogue');
  identities.add(identity);
}
const signature = createHmac('sha256', secret).update(JSON.stringify(payload)).digest('hex');
await writeFile(outputPath, JSON.stringify({ payload, signature }, null, 2) + '\\n', { flag: 'wx' });
process.stdout.write(`Signed ${identities.size} KeeyX player records.\\n`);
