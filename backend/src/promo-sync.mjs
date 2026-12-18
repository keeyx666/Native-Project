// Sinkron promo VIP dari workflow "Atur Promo VIP" (promo/promo.json di repo) ke tabel vip_promotions.
// Satu diskon persen untuk SEMUA paket, supaya harga yang ditagih server sama dengan yang tampil di aplikasi.
// Aktif hanya bila PROMO_JSON_URL (https) diisi di .env. Dicek tiap 10 menit.

export const PROMO_EVERY_MS = 10 * 60 * 1000;

/** Validasi isi promo.json → {active, start, end, discount} atau null bila tidak sah. */
export function parsePromo(j) {
  if (!j || typeof j !== 'object') return null;
  if (j.active !== true) return { active: false };
  const start = Number(j.start_ms), end = Number(j.end_ms);
  let discount = Number.isInteger(j.discount) ? j.discount : null;
  if (discount === null && Number(j.normal) > Number(j.price) && Number(j.price) > 0) {
    discount = Math.round((1 - Number(j.price) / Number(j.normal)) * 100); // skema 1 lama
  }
  if (!Number.isSafeInteger(start) || !Number.isSafeInteger(end) || start <= 0 || end <= start) return null;
  if (!Number.isInteger(discount) || discount < 1 || discount > 80) return null;
  return { active: true, start: new Date(start), end: new Date(end), discount };
}

/** Terapkan ke DB: semua paket di vip_catalog mendapat diskon yang sama (atau dimatikan). */
export async function applyPromo(pool, promo) {
  if (!promo) return false;
  if (!promo.active) {
    await pool.query('UPDATE vip_promotions SET enabled=false, updated_at=now() WHERE enabled=true');
    return true;
  }
  await pool.query(
    `INSERT INTO vip_promotions(plan_id,discount_percent,enabled,starts_at,ends_at,updated_at)
     SELECT plan_id,$1,true,$2,$3,now() FROM vip_catalog
     ON CONFLICT(plan_id) DO UPDATE SET discount_percent=EXCLUDED.discount_percent,enabled=true,
       starts_at=EXCLUDED.starts_at,ends_at=EXCLUDED.ends_at,updated_by=NULL,updated_at=now()`,
    [promo.discount, promo.start.toISOString(), promo.end.toISOString()]);
  return true;
}

/**
 * Ringkas baris vip_promotions (yang enabled) menjadi bentuk promo.json skema 2 untuk aplikasi.
 * Aplikasi memakai satu diskon untuk semua paket, jadi diambil diskon terkecil dan jendela waktu irisan
 * semua baris supaya tampilan di aplikasi tidak pernah lebih besar daripada yang ditagih server.
 */
export function promoFromRows(rows, now = new Date()) {
  const off = { schema: 2, active: false, start_ms: 0, end_ms: 0 };
  if (!Array.isArray(rows) || !rows.length) return off;
  const discount = Math.min(...rows.map(r => Number(r.discount_percent)));
  const start = Math.max(...rows.map(r => new Date(r.starts_at).getTime()));
  const end = Math.min(...rows.map(r => new Date(r.ends_at).getTime()));
  if (!Number.isInteger(discount) || discount < 1 || discount > 80) return off;
  if (!Number.isSafeInteger(start) || !Number.isSafeInteger(end) || start <= 0 || end <= start || end <= now.getTime()) return off;
  return { schema: 2, active: true, start_ms: start, end_ms: end, discount };
}

/** Token hanya dikirim ke raw.githubusercontent.com (repo privat), tidak pernah ke host lain. */
export function promoHeaders(url, token) {
  const headers = { 'Cache-Control': 'no-cache' };
  try {
    if (token && new URL(url).hostname === 'raw.githubusercontent.com') headers.Authorization = `token ${token}`;
  } catch { /* url tidak sah: tanpa token */ }
  return headers;
}

export function startPromoSync(pool, url, fetchImpl = globalThis.fetch, token = '') {
  if (!url || !/^https:\/\//.test(url)) return null;
  let last = '';
  const tick = async () => {
    try {
      const r = await fetchImpl(url + (url.includes('?') ? '&' : '?') + 't=' + Math.floor(Date.now() / PROMO_EVERY_MS),
        { signal: AbortSignal.timeout(8000), headers: promoHeaders(url, token) });
      if (!r.ok) { console.error('promo_sync_http', { status: r.status }); return; }
      const text = await r.text();
      if (text.length > 65536 || text === last) return;
      const promo = parsePromo(JSON.parse(text));
      if (await applyPromo(pool, promo)) last = text;
    } catch (e) {
      console.error('promo_sync_failed', { name: e?.name || 'Error' });
    }
  };
  void tick();
  return setInterval(() => void tick(), PROMO_EVERY_MS).unref();
}
