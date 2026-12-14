import http from 'node:http';
import { randomBytes, createHash, createHmac, timingSafeEqual, createSign } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { OAuth2Client } from 'google-auth-library';
import nodemailer from 'nodemailer';
import pg from 'pg';

const { Pool } = pg;
const env = process.env;
const required = ['DATABASE_URL', 'GOOGLE_WEB_CLIENT_ID', 'OTP_HMAC_SECRET', 'VIP_RSA_PRIVATE_KEY_PATH', 'SMTP_HOST', 'SMTP_USER', 'SMTP_PASS', 'SMTP_FROM'];
const missing = required.filter(k => !env[k]);
if (missing.length) { console.error(`Missing required environment: ${missing.join(', ')}`); process.exit(1); }
if (Buffer.from(env.OTP_HMAC_SECRET).length < 32) throw new Error('OTP_HMAC_SECRET must be at least 32 bytes');
if (env.PAYMENT_WEBHOOK_SECRET && Buffer.from(env.PAYMENT_WEBHOOK_SECRET).length < 32) throw new Error('PAYMENT_WEBHOOK_SECRET must be at least 32 bytes');
const pool = new Pool({ connectionString: env.DATABASE_URL, ssl: env.PGSSLMODE === 'disable' ? false : { rejectUnauthorized: true }, max: 10, idleTimeoutMillis: 30000 });
const google = new OAuth2Client(env.GOOGLE_WEB_CLIENT_ID);
const mailer = nodemailer.createTransport({ host: env.SMTP_HOST, port: Number(env.SMTP_PORT || 587), secure: env.SMTP_SECURE === 'true', auth: { user: env.SMTP_USER, pass: env.SMTP_PASS } });
const vipPrivateKey = await readFile(env.VIP_RSA_PRIVATE_KEY_PATH, 'utf8');
const accessTtl = clampInt(env.ACCESS_TOKEN_TTL_SECONDS, 900, 300, 3600);
const refreshDays = clampInt(env.REFRESH_TOKEN_TTL_DAYS, 30, 1, 90);
const otpTtl = clampInt(env.OTP_TTL_SECONDS, 300, 120, 600);
const otpMax = clampInt(env.OTP_MAX_ATTEMPTS, 5, 3, 8);
const server = http.createServer((req, res) => void route(req, res));
server.headersTimeout = 10000; server.requestTimeout = 15000; server.maxRequestsPerSocket = 100;
server.listen(Number(env.PORT || 8080), '0.0.0.0', () => console.log(`KeeyX API listening on ${env.PORT || 8080}`));

async function route(req, res) {
  setHeaders(res);
  if (req.method === 'OPTIONS') { res.writeHead(204).end(); return; }
  if (req.method === 'GET' && req.url === '/healthz') { send(res, 200, { status: 'ok' }); return; }
  try {
    if (req.method === 'POST' && req.url === '/v1/payments/midtrans/webhook') return await midtransWebhook(req, res);
    if (req.method === 'POST' && req.url === '/v1/wallet/topups') return await createWalletTopup(req, res);
    if (req.method === 'GET' && req.url === '/v1/wallet') return await getWallet(req, res);
    if (req.method === 'GET' && req.url === '/v1/wallet/transactions') return await listWalletTransactions(req, res);
    const walletStatusMatch = req.method === 'GET' && req.url.match(/^\/v1\/wallet\/topups\/([A-Za-z0-9-]{1,64})\/status$/);
    if (walletStatusMatch) return await getWalletTopupStatus(req, res, walletStatusMatch[1]);
    if (req.method === 'POST' && req.url === '/v1/payments/webhook') return await paymentWebhook(req, res);
    if (req.method === 'POST' && req.url === '/v1/payments/paypal/webhook') return await paypalWebhook(req, res);
    if (req.method === 'POST' && req.url === '/v1/payments/paypal/capture') return await capturePaypalOrder(req, res);
    if (req.method === 'GET' && req.url === '/v1/payments/catalog') return send(res, 200, { currency: 'IDR', plans: paymentPlans() });
    if (req.method === 'POST' && req.url === '/v1/payments/orders') return await createPaymentOrder(req, res);
    if (req.method === 'GET' && req.url === '/v1/payments/orders') return await listPaymentOrders(req, res);
    const paymentStatusMatch = req.method === 'GET' && req.url.match(/^\/v1\/payments\/orders\/([A-Za-z0-9-]{1,64})\/status$/);
    if (paymentStatusMatch) return await getPaymentOrderStatus(req, res, paymentStatusMatch[1]);
    if (req.method === 'POST' && req.url === '/v1/auth/session') return await googleSession(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/email/otp/request') return await otpRequest(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/email/otp/verify') return await otpVerify(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/refresh') return await refresh(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/logout') return await logout(req, res);
    if (req.method === 'GET' && req.url === '/v1/me/entitlement') return await entitlement(req, res);
    send(res, 404, { error: 'not_found' });
  } catch (e) {
    console.error('request_failed', { path: req.url, name: e?.name || 'Error' });
    send(res, 500, { error: 'server_error' });
  }
}

const PAYMENT_PLANS = Object.freeze([
  { id: 'vip-7d', days: 7, amount: 50000 },
  { id: 'vip-14d', days: 14, amount: 100000 },
  { id: 'vip-30d', days: 30, amount: 200000 },
  { id: 'vip-90d', days: 90, amount: 500000 },
  { id: 'vip-120d', days: 120, amount: 650000 },
  { id: 'vip-180d', days: 180, amount: 900000 },
  { id: 'vip-365d', days: 365, amount: 1500000 }
]);
function paypalConfigured() {
  return !!(env.PAYPAL_CLIENT_ID && env.PAYPAL_CLIENT_SECRET && env.PAYPAL_WEBHOOK_ID &&
    validHttpsUrl(env.PAYPAL_RETURN_URL) && validHttpsUrl(env.PAYPAL_CANCEL_URL) &&
    PAYMENT_PLANS.every(p => validUsd(env[`PAYPAL_PRICE_${p.id.replaceAll('-', '_').toUpperCase()}`])));
}
function paypalBaseUrl() {
  return env.PAYPAL_ENV === 'live' ? 'https://api-m.paypal.com' : 'https://api-m.sandbox.paypal.com';
}
function paypalPrice(plan) { return env[`PAYPAL_PRICE_${plan.id.replaceAll('-', '_').toUpperCase()}`]; }
function midtransConfigured() {
  return !!(env.MIDTRANS_SERVER_KEY && env.MIDTRANS_CLIENT_KEY && ['sandbox','production'].includes(env.MIDTRANS_ENV || 'sandbox'));
}
function midtransSnapBaseUrl() {
  return env.MIDTRANS_ENV === 'production' ? 'https://app.midtrans.com' : 'https://app.sandbox.midtrans.com';
}
function midtransCoreBaseUrl() {
  return env.MIDTRANS_ENV === 'production' ? 'https://api.midtrans.com' : 'https://api.sandbox.midtrans.com';
}
function paymentPlans() {
  return PAYMENT_PLANS.map(p => ({ ...p, currency: 'IDR', providers: { midtrans: midtransConfigured() ? { enabled: true, environment: env.MIDTRANS_ENV || 'sandbox' } : { enabled: false } } }));
}
async function createPaymentOrder(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!midtransConfigured()) return send(res, 503, { error: 'midtrans_not_configured', checkout_available: false });
  const b = await body(req); const plan = PAYMENT_PLANS.find(p => p.id === b.plan_id);
  if (!plan) return send(res, 400, { error: 'invalid_plan' });
  const q = await pool.query(`INSERT INTO payment_orders(account_id,plan_id,amount,currency,status,provider) VALUES($1,$2,$3,'IDR','pending','midtrans') RETURNING id,plan_id,amount,currency,status,created_at`, [account.id, plan.id, plan.amount]);
  const local = q.rows[0];
  try {
    const snap = await midtransRequest('/snap/v1/transactions', {
      method: 'POST',
      headers: { 'Idempotency-Key': `keeyx-${local.id}` },
      body: JSON.stringify({
        transaction_details: { order_id: local.id, gross_amount: plan.amount },
        item_details: [{ id: plan.id, price: plan.amount, quantity: 1, name: `KeeyX VIP ${plan.days} hari` }],
        customer_details: { email: account.email },
        callbacks: { finish: env.MIDTRANS_FINISH_URL || undefined }
      })
    });
    if (!isString(snap.token, 4096) || !validHttpsUrl(snap.redirect_url)) throw new Error('Midtrans did not return a valid Snap checkout');
    await pool.query('UPDATE payment_orders SET midtrans_order_id=$2 WHERE id=$1', [local.id, local.id]);
    send(res, 201, { order: local, provider: 'midtrans', currency: 'IDR', snap_token: snap.token, checkout_url: snap.redirect_url, checkout_available: true });
  } catch (e) {
    await pool.query(`UPDATE payment_orders SET status='failed' WHERE id=$1 AND status='pending'`, [local.id]);
    throw e;
  }
}
async function midtransRequest(path, options = {}) {
  if (!midtransConfigured()) throw new Error('Midtrans is not configured');
  const auth = Buffer.from(`${env.MIDTRANS_SERVER_KEY}:`).toString('base64');
  const base = path.startsWith('/snap/') ? midtransSnapBaseUrl() : midtransCoreBaseUrl();
  const response = await fetch(`${base}${path}`, { ...options, headers: { Authorization: `Basic ${auth}`, 'Content-Type': 'application/json', Accept: 'application/json', ...(options.headers || {}) }, signal: AbortSignal.timeout(15000) });
  const data = await safeJson(response);
  if (!response.ok) throw new Error(`Midtrans API returned HTTP ${response.status}`);
  return data;
}
async function midtransWebhook(req, res) {
  if (!midtransConfigured()) return send(res, 503, { error: 'midtrans_not_configured' });
  const b = await body(req);
  if (!isString(b.order_id, 64) || !isString(b.status_code, 8) || !isString(b.gross_amount, 32) || !isString(b.signature_key, 256)) return send(res, 400, { error: 'invalid_notification' });
  const expected = createHash('sha512').update(`${b.order_id}${b.status_code}${b.gross_amount}${env.MIDTRANS_SERVER_KEY}`).digest('hex');
  const supplied = Buffer.from(b.signature_key, 'hex'); const wanted = Buffer.from(expected, 'hex');
  if (supplied.length !== wanted.length || !timingSafeEqual(supplied, wanted)) return send(res, 401, { error: 'invalid_notification_signature' });
  const walletQ = await pool.query(`SELECT id,amount,currency,status,provider_order_id FROM wallet_topups WHERE provider_order_id=$1 AND provider='midtrans'`, [b.order_id]);
  if (walletQ.rows[0]) return await settleWalletTopupFromProvider(walletQ.rows[0], res);
  const localQ = await pool.query(`SELECT id,amount,currency,status,provider FROM payment_orders WHERE id=$1 AND provider='midtrans'`, [b.order_id]);
  const local = localQ.rows[0]; if (!local) return send(res, 404, { error: 'order_not_found' });
  const status = await midtransRequest(`/v2/${encodeURIComponent(local.id)}/status`);
  if (status.status_code !== '200' || status.order_id !== local.id || Number(status.gross_amount) !== Number(local.amount) || status.currency !== 'IDR') return send(res, 409, { error: 'order_mismatch' });
  const eventId = `${status.transaction_id || local.id}:${status.transaction_status || 'unknown'}:${status.fraud_status || ''}`;
  const settled = status.transaction_status === 'settlement' || (status.transaction_status === 'capture' && status.fraud_status === 'accept');
  const failed = ['deny','cancel','expire','failure'].includes(status.transaction_status);
  if (!settled && !failed) return send(res, 200, { received: true, pending: true });
  const c = await pool.connect();
  try {
    await c.query('BEGIN');
    const locked = await c.query('SELECT * FROM payment_orders WHERE id=$1 FOR UPDATE', [local.id]); const order = locked.rows[0];
    if (!order || order.provider !== 'midtrans' || Number(order.amount) !== Number(status.gross_amount) || order.currency !== 'IDR') throw new Error('Midtrans order validation failed');
    if (order.status === 'paid') { await c.query('COMMIT'); return send(res, 200, { received: true, duplicate: true }); }
    const ev = await c.query(`INSERT INTO payment_events(provider,provider_event_id,order_id,payload_hash) VALUES('midtrans',$1,$2,$3) ON CONFLICT(provider,provider_event_id) DO NOTHING RETURNING id`, [eventId, order.id, sha(JSON.stringify(status))]);
    if (!ev.rowCount) { await c.query('COMMIT'); return send(res, 200, { received: true, duplicate: true }); }
    if (settled) {
      const plan = PAYMENT_PLANS.find(p => p.id === order.plan_id); if (!plan) throw new Error('Unknown stored VIP plan');
      const a = await c.query('SELECT vip_expires_at FROM accounts WHERE id=$1 FOR UPDATE', [order.account_id]);
      const expiry = Math.max(epoch(), Number(a.rows[0]?.vip_expires_at || 0)) + plan.days * 86400;
      await c.query('UPDATE accounts SET vip_active=true,vip_expires_at=$2 WHERE id=$1', [order.account_id, expiry]);
      await c.query(`UPDATE payment_orders SET status='paid',provider_reference=$2,paid_at=now() WHERE id=$1`, [order.id, status.transaction_id || null]);
    } else {
      await c.query(`UPDATE payment_orders SET status='failed',provider_reference=$2 WHERE id=$1 AND status='pending'`, [order.id, status.transaction_id || null]);
    }
    await c.query('COMMIT'); send(res, 200, { received: true, paid: settled });
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}


async function createWalletTopup(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!midtransConfigured()) return send(res, 503, { error: 'midtrans_not_configured', checkout_available: false });
  const b = await body(req); const amount = Number(b.amount);
  if (!Number.isSafeInteger(amount) || amount < 10000 || amount > 5000000) return send(res, 400, { error: 'invalid_amount', min: 10000, max: 5000000, currency: 'IDR' });
  const pending = await pool.query(`SELECT count(*)::int AS count FROM wallet_topups WHERE account_id=$1 AND status='pending' AND created_at > now() - interval '24 hours'`, [account.id]);
  if (pending.rows[0].count >= 3) return send(res, 429, { error: 'too_many_pending_topups' });
  const inserted = await pool.query(`INSERT INTO wallet_topups(account_id,amount,currency,status,provider) VALUES($1,$2,'IDR','pending','midtrans') RETURNING id,amount,currency,status,created_at`, [account.id, amount]);
  const local = inserted.rows[0]; const providerOrderId = `kxw-${local.id}`;
  try {
    const snap = await midtransRequest('/snap/v1/transactions', { method: 'POST', headers: { 'Idempotency-Key': `keeyx-wallet-${local.id}` }, body: JSON.stringify({ transaction_details: { order_id: providerOrderId, gross_amount: amount }, item_details: [{ id: 'wallet-topup', price: amount, quantity: 1, name: 'KeeyX Wallet Top-up' }], customer_details: { email: account.email } }) });
    if (!isString(snap.token, 4096) || !validHttpsUrl(snap.redirect_url)) throw new Error('Midtrans did not return a valid Snap checkout');
    await pool.query('UPDATE wallet_topups SET provider_order_id=$2 WHERE id=$1', [local.id, providerOrderId]);
    send(res, 201, { topup: { ...local, id: local.id }, provider: 'midtrans', checkout_url: snap.redirect_url, snap_token: snap.token, checkout_available: true });
  } catch (e) { await pool.query(`UPDATE wallet_topups SET status='failed' WHERE id=$1 AND status='pending'`, [local.id]); throw e; }
}
async function getWallet(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query(`SELECT balance,updated_at FROM wallet_accounts WHERE account_id=$1`, [account.id]);
  const row = q.rows[0] || { balance: '0', updated_at: null };
  send(res, 200, { balance: Number(row.balance), currency: 'IDR', updated_at: row.updated_at });
}
async function listWalletTransactions(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query(`SELECT id,topup_id,entry_type,amount,currency,description,created_at FROM wallet_ledger WHERE account_id=$1 ORDER BY created_at DESC LIMIT 100`, [account.id]);
  send(res, 200, { transactions: q.rows.map(x => ({ ...x, amount: Number(x.amount) })), currency: 'IDR' });
}
async function getWalletTopupStatus(req, res, id) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query(`SELECT id,amount,currency,status,provider_order_id,created_at,paid_at FROM wallet_topups WHERE id=$1 AND account_id=$2`, [id, account.id]);
  const topup = q.rows[0]; if (!topup) return send(res, 404, { error: 'topup_not_found' });
  if (topup.status !== 'pending') return send(res, 200, { topup: publicTopup(topup) });
  if (!midtransConfigured() || !topup.provider_order_id) return send(res, 503, { error: 'midtrans_not_configured' });
  const status = await midtransRequest(`/v2/${encodeURIComponent(topup.provider_order_id)}/status`);
  if (status.status_code !== '200' || status.order_id !== topup.provider_order_id || Number(status.gross_amount) !== Number(topup.amount) || status.currency !== 'IDR') return send(res, 409, { error: 'order_mismatch' });
  const settled = status.transaction_status === 'settlement' || (status.transaction_status === 'capture' && status.fraud_status === 'accept');
  const failed = ['deny','cancel','expire','failure'].includes(status.transaction_status);
  if (settled || failed) await applyWalletTopupSettlement({ topupId: topup.id, providerStatus: status, settled });
  const refreshed = await pool.query(`SELECT id,amount,currency,status,created_at,paid_at FROM wallet_topups WHERE id=$1 AND account_id=$2`, [id, account.id]);
  send(res, 200, { topup: publicTopup(refreshed.rows[0]), provider_status: status.transaction_status || 'pending' });
}
async function settleWalletTopupFromProvider(local, res) {
  const status = await midtransRequest(`/v2/${encodeURIComponent(local.provider_order_id)}/status`);
  if (status.status_code !== '200' || status.order_id !== local.provider_order_id || Number(status.gross_amount) !== Number(local.amount) || status.currency !== 'IDR') return send(res, 409, { error: 'order_mismatch' });
  const settled = status.transaction_status === 'settlement' || (status.transaction_status === 'capture' && status.fraud_status === 'accept');
  const failed = ['deny','cancel','expire','failure'].includes(status.transaction_status);
  if (settled || failed) await applyWalletTopupSettlement({ topupId: local.id, providerStatus: status, settled });
  send(res, 200, { received: true, wallet_topup: true, paid: settled, pending: !settled && !failed });
}
async function applyWalletTopupSettlement({ topupId, providerStatus, settled }) {
  const c = await pool.connect();
  try {
    await c.query('BEGIN');
    const locked = await c.query('SELECT * FROM wallet_topups WHERE id=$1 FOR UPDATE', [topupId]); const topup = locked.rows[0];
    if (!topup) throw new Error('Wallet top-up not found');
    if (topup.status !== 'pending') { await c.query('COMMIT'); return; }
    if (settled) {
      await c.query(`INSERT INTO wallet_accounts(account_id,balance) VALUES($1,0) ON CONFLICT(account_id) DO NOTHING`, [topup.account_id]);
      await c.query(`UPDATE wallet_accounts SET balance=balance+$2,updated_at=now() WHERE account_id=$1`, [topup.account_id, topup.amount]);
      await c.query(`INSERT INTO wallet_ledger(account_id,topup_id,entry_type,amount,currency,description) VALUES($1,$2,'credit',$3,'IDR','Verified Midtrans wallet top-up') ON CONFLICT(topup_id) DO NOTHING`, [topup.account_id, topup.id, topup.amount]);
      await c.query(`UPDATE wallet_topups SET status='paid',provider_reference=$2,paid_at=now() WHERE id=$1`, [topup.id, providerStatus.transaction_id || null]);
    } else {
      await c.query(`UPDATE wallet_topups SET status='failed',provider_reference=$2 WHERE id=$1 AND status='pending'`, [topup.id, providerStatus.transaction_id || null]);
    }
    await c.query('COMMIT');
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}
function publicTopup(t) { return { id: t.id, amount: Number(t.amount), currency: t.currency, status: t.status, created_at: t.created_at, paid_at: t.paid_at || null }; }

async function getPaymentOrderStatus(req, res, orderId) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!midtransConfigured()) return send(res, 503, { error: 'midtrans_not_configured' });
  const found = await pool.query(`SELECT id,plan_id,amount,currency,status,provider,created_at,paid_at FROM payment_orders WHERE id=$1 AND account_id=$2 LIMIT 1`, [orderId, account.id]);
  const order = found.rows[0]; if (!order) return send(res, 404, { error: 'order_not_found' });
  if (order.provider !== 'midtrans') return send(res, 409, { error: 'unsupported_payment_provider' });
  if (order.status === 'paid' || order.status === 'failed') return send(res, 200, { order: publicPaymentStatus(order), provider_status: order.status });
  const status = await midtransRequest(`/v2/${encodeURIComponent(order.id)}/status`);
  if (status.status_code !== '200' || status.order_id !== order.id || Number(status.gross_amount) !== Number(order.amount) || status.currency !== 'IDR') return send(res, 409, { error: 'order_mismatch' });
  const settled = status.transaction_status === 'settlement' || (status.transaction_status === 'capture' && status.fraud_status === 'accept');
  const failed = ['deny','cancel','expire','failure'].includes(status.transaction_status);
  if (settled || failed) {
    const eventId = `${status.transaction_id || order.id}:${status.transaction_status || 'unknown'}:${status.fraud_status || ''}`;
    const c = await pool.connect();
    try {
      await c.query('BEGIN');
      const locked = await c.query('SELECT * FROM payment_orders WHERE id=$1 AND account_id=$2 FOR UPDATE', [order.id, account.id]);
      const current = locked.rows[0];
      if (!current || current.provider !== 'midtrans' || Number(current.amount) !== Number(status.gross_amount) || current.currency !== 'IDR') throw new Error('Midtrans order validation failed');
      if (current.status === 'pending') {
        await c.query(`INSERT INTO payment_events(provider,provider_event_id,order_id,payload_hash) VALUES('midtrans',$1,$2,$3) ON CONFLICT(provider,provider_event_id) DO NOTHING`, [eventId, current.id, sha(JSON.stringify(status))]);
        if (settled) {
          const plan = PAYMENT_PLANS.find(p => p.id === current.plan_id); if (!plan) throw new Error('Unknown stored VIP plan');
          const a = await c.query('SELECT vip_expires_at FROM accounts WHERE id=$1 FOR UPDATE', [current.account_id]);
          const expiry = Math.max(epoch(), Number(a.rows[0]?.vip_expires_at || 0)) + plan.days * 86400;
          await c.query('UPDATE accounts SET vip_active=true,vip_expires_at=$2 WHERE id=$1', [current.account_id, expiry]);
          await c.query(`UPDATE payment_orders SET status='paid',provider_reference=$2,paid_at=now() WHERE id=$1`, [current.id, status.transaction_id || null]);
        } else {
          await c.query(`UPDATE payment_orders SET status='failed',provider_reference=$2 WHERE id=$1 AND status='pending'`, [current.id, status.transaction_id || null]);
        }
      }
      await c.query('COMMIT');
    } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
  }
  const refreshed = await pool.query(`SELECT id,plan_id,amount,currency,status,created_at,paid_at FROM payment_orders WHERE id=$1 AND account_id=$2`, [order.id, account.id]);
  send(res, 200, { order: publicPaymentStatus(refreshed.rows[0]), provider_status: status.transaction_status || 'pending' });
}
function publicPaymentStatus(order) {
  return { id: order.id, plan_id: order.plan_id, amount: Number(order.amount), currency: order.currency, status: order.status, created_at: order.created_at, paid_at: order.paid_at || null };
}

async function listPaymentOrders(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query(`SELECT id,plan_id,amount,currency,status,created_at,paid_at FROM payment_orders WHERE account_id=$1 ORDER BY created_at DESC LIMIT 50`, [account.id]);
  send(res, 200, { orders: q.rows });
}
let paypalTokenCache = null;
async function paypalAccessToken() {
  if (!paypalConfigured()) throw new Error('PayPal is not configured');
  if (paypalTokenCache && paypalTokenCache.expiresAt > Date.now() + 60000) return paypalTokenCache.value;
  const basic = Buffer.from(`${env.PAYPAL_CLIENT_ID}:${env.PAYPAL_CLIENT_SECRET}`).toString('base64');
  const response = await fetch(`${paypalBaseUrl()}/v1/oauth2/token`, { method: 'POST', headers: { Authorization: `Basic ${basic}`, 'Content-Type': 'application/x-www-form-urlencoded' }, body: 'grant_type=client_credentials', signal: AbortSignal.timeout(10000) });
  const data = await safeJson(response);
  if (!response.ok || !isString(data.access_token, 8192)) throw new Error('PayPal OAuth token request failed');
  paypalTokenCache = { value: data.access_token, expiresAt: Date.now() + Math.max(60, Number(data.expires_in || 300)) * 1000 };
  return paypalTokenCache.value;
}
async function paypalRequest(path, token, options = {}) {
  const response = await fetch(`${paypalBaseUrl()}${path}`, { ...options, headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json', ...(options.headers || {}) }, signal: AbortSignal.timeout(15000) });
  const data = await safeJson(response);
  if (!response.ok) { const e = new Error(`PayPal API returned HTTP ${response.status}`); e.paypalStatus = response.status; throw e; }
  return data;
}
async function safeJson(response) { try { return await response.json(); } catch { return {}; } }
async function capturePaypalOrder(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!paypalConfigured()) return send(res, 503, { error: 'paypal_not_configured' });
  const b = await body(req); if (!isString(b.order_id, 64)) return send(res, 400, { error: 'invalid_order' });
  const q = await pool.query(`SELECT id,paypal_order_id,paypal_amount,paypal_currency,status FROM payment_orders WHERE id=$1 AND account_id=$2`, [b.order_id, account.id]);
  const local = q.rows[0]; if (!local || !local.paypal_order_id) return send(res, 404, { error: 'order_not_found' });
  if (local.status === 'paid') return send(res, 200, { paid: true, already_paid: true });
  const token = await paypalAccessToken();
  const captured = await paypalRequest(`/v2/checkout/orders/${encodeURIComponent(local.paypal_order_id)}/capture`, token, { method: 'POST', headers: { 'PayPal-Request-Id': `keeyx-capture-${local.id}` }, body: '{}' });
  if (captured.status !== 'COMPLETED') return send(res, 409, { error: 'payment_not_completed', provider_status: captured.status || 'UNKNOWN' });
  const purchase = (captured.purchase_units || []).find(x => x.custom_id === local.id || x.reference_id === local.id);
  const capture = purchase?.payments?.captures?.find(x => x.status === 'COMPLETED');
  if (!purchase || !capture || !sameMoney(capture.amount, local.paypal_amount, local.paypal_currency)) return send(res, 409, { error: 'paypal_amount_mismatch' });
  await finalizePaypalPayment({ orderId: local.id, eventId: `capture:${capture.id}`, captureId: capture.id, amount: capture.amount });
  send(res, 200, { paid: true, order_id: local.id });
}
async function paypalWebhook(req, res) {
  if (!paypalConfigured()) return send(res, 503, { error: 'paypal_not_configured' });
  const raw = await rawBody(req); let event; try { event = JSON.parse(raw.toString('utf8')); } catch { return send(res, 400, { error: 'invalid_payload' }); }
  const h = req.headers;
  const transmissionId = h['paypal-transmission-id'], transmissionTime = h['paypal-transmission-time'], certUrl = h['paypal-cert-url'], authAlgo = h['paypal-auth-algo'], transmissionSig = h['paypal-transmission-sig'];
  if (![transmissionId, transmissionTime, certUrl, authAlgo, transmissionSig].every(x => typeof x === 'string' && x.length <= 2048)) return send(res, 401, { error: 'invalid_webhook_headers' });
  const token = await paypalAccessToken();
  const verification = await paypalRequest('/v1/notifications/verify-webhook-signature', token, { method: 'POST', body: JSON.stringify({ auth_algo: authAlgo, cert_url: certUrl, transmission_id: transmissionId, transmission_sig: transmissionSig, transmission_time: transmissionTime, webhook_id: env.PAYPAL_WEBHOOK_ID, webhook_event: event }) });
  if (verification.verification_status !== 'SUCCESS') return send(res, 401, { error: 'webhook_signature_invalid' });
  if (event.event_type !== 'PAYMENT.CAPTURE.COMPLETED') return send(res, 200, { received: true, ignored: true });
  const resource = event.resource || {}; const orderId = resource.supplementary_data?.related_ids?.order_id;
  const captureId = resource.id; if (!isString(orderId, 128) || !isString(captureId, 128) || !isString(event.id, 128)) return send(res, 400, { error: 'invalid_capture_event' });
  const localQ = await pool.query('SELECT id,paypal_amount,paypal_currency FROM payment_orders WHERE paypal_order_id=$1 AND provider=$2', [orderId, 'paypal']);
  const local = localQ.rows[0]; if (!local) return send(res, 404, { error: 'order_not_found' });
  if (!sameMoney(resource.amount, local.paypal_amount, local.paypal_currency)) return send(res, 409, { error: 'paypal_amount_mismatch' });
  const details = await paypalRequest(`/v2/checkout/orders/${encodeURIComponent(orderId)}`, token);
  const purchase = (details.purchase_units || []).find(x => x.custom_id === local.id || x.reference_id === local.id);
  if (details.status !== 'COMPLETED' || !purchase || !sameMoney(purchase.amount, local.paypal_amount, local.paypal_currency)) return send(res, 409, { error: 'paypal_order_not_completed' });
  await finalizePaypalPayment({ orderId: local.id, eventId: event.id, captureId, amount: resource.amount });
  send(res, 200, { received: true });
}
async function finalizePaypalPayment({ orderId, eventId, captureId, amount }) {
  const c = await pool.connect();
  try {
    await c.query('BEGIN');
    const q = await c.query('SELECT * FROM payment_orders WHERE id=$1 FOR UPDATE', [orderId]); const order = q.rows[0];
    if (!order) throw new Error('PayPal order disappeared');
    if (order.status === 'paid') { await c.query('COMMIT'); return; }
    if (order.provider !== 'paypal' || !sameMoney(amount, order.paypal_amount, order.paypal_currency)) throw new Error('PayPal order validation failed');
    const ev = await c.query(`INSERT INTO payment_events(provider,provider_event_id,order_id,payload_hash) VALUES('paypal',$1,$2,$3) ON CONFLICT(provider,provider_event_id) DO NOTHING RETURNING id`, [eventId, order.id, sha(JSON.stringify({ eventId, captureId, amount }))]);
    if (!ev.rowCount) { await c.query('COMMIT'); return; }
    const plan = PAYMENT_PLANS.find(p => p.id === order.plan_id); if (!plan) throw new Error('Unknown stored VIP plan');
    const a = await c.query('SELECT vip_expires_at FROM accounts WHERE id=$1 FOR UPDATE', [order.account_id]);
    const start = Math.max(epoch(), Number(a.rows[0]?.vip_expires_at || 0)); const expiry = start + plan.days * 86400;
    await c.query('UPDATE accounts SET vip_active=true,vip_expires_at=$2 WHERE id=$1', [order.account_id, expiry]);
    await c.query(`UPDATE payment_orders SET status='paid',provider_reference=$2,paypal_capture_id=$2,paid_at=now() WHERE id=$1`, [order.id, captureId]);
    await c.query('COMMIT');
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}
function sameMoney(actual, expectedValue, expectedCurrency) {
  return !!actual && actual.currency_code === expectedCurrency && typeof actual.value === 'string' && actual.value === expectedValue;
}
function validUsd(v) { return typeof v === 'string' && /^\d{1,7}\.\d{2}$/.test(v) && Number(v) > 0; }
function validHttpsUrl(v) { try { const u = new URL(v); return u.protocol === 'https:' && !u.username && !u.password; } catch { return false; } }

async function paymentWebhook(req, res) {
  if (!env.PAYMENT_WEBHOOK_SECRET) return send(res, 503, { error: 'payment_provider_not_configured' });
  const raw = await rawBody(req); const timestamp = req.headers['x-keeyx-timestamp']; const signature = req.headers['x-keeyx-signature'];
  if (typeof timestamp !== 'string' || !/^\d{10}$/.test(timestamp) || Math.abs(epoch() - Number(timestamp)) > 300 || typeof signature !== 'string' || !/^[a-f0-9]{64}$/i.test(signature)) return send(res, 401, { error: 'invalid_webhook_signature' });
  const expected = createHmac('sha256', env.PAYMENT_WEBHOOK_SECRET).update(`${timestamp}.`).update(raw).digest();
  const supplied = Buffer.from(signature, 'hex'); if (supplied.length !== expected.length || !timingSafeEqual(supplied, expected)) return send(res, 401, { error: 'invalid_webhook_signature' });
  let event; try { event = JSON.parse(raw); } catch { return send(res, 400, { error: 'invalid_payload' }); }
  if (!isString(event.event_id, 200) || !isString(event.order_id, 64) || !['paid','failed'].includes(event.status) || !Number.isSafeInteger(event.amount) || event.amount < 1 || event.currency !== 'IDR') return send(res, 400, { error: 'invalid_payload' });
  const c = await pool.connect();
  try {
    await c.query('BEGIN');
    const prior = await c.query('SELECT id FROM payment_events WHERE provider=$1 AND provider_event_id=$2', ['generic', event.event_id]);
    if (prior.rowCount) { await c.query('COMMIT'); return send(res, 200, { received: true, duplicate: true }); }
    const q = await c.query('SELECT * FROM payment_orders WHERE id=$1 FOR UPDATE', [event.order_id]); const order = q.rows[0];
    if (!order || order.provider !== 'generic' || Number(order.amount) !== event.amount || order.currency !== event.currency) { await c.query('ROLLBACK'); return send(res, 409, { error: 'order_mismatch' }); }
    if (order.status === 'paid') { await c.query('ROLLBACK'); return send(res, 409, { error: 'order_already_paid' }); }
    await c.query('INSERT INTO payment_events(provider,provider_event_id,order_id,payload_hash) VALUES($1,$2,$3,$4)', ['generic', event.event_id, order.id, sha(raw)]);
    if (event.status === 'paid') {
      const plan = PAYMENT_PLANS.find(p => p.id === order.plan_id); if (!plan) throw new Error('unknown stored payment plan');
      const a = await c.query('SELECT vip_expires_at FROM accounts WHERE id=$1 FOR UPDATE', [order.account_id]);
      const start = Math.max(epoch(), Number(a.rows[0]?.vip_expires_at || 0)); const expiry = start + plan.days * 86400;
      await c.query('UPDATE accounts SET vip_active=true,vip_expires_at=$2 WHERE id=$1', [order.account_id, expiry]);
      await c.query(`UPDATE payment_orders SET status='paid',provider_reference=$2,paid_at=now() WHERE id=$1`, [order.id, isString(event.provider_reference, 200) ? event.provider_reference : null]);
    } else {
      await c.query(`UPDATE payment_orders SET status='failed',provider_reference=$2 WHERE id=$1`, [order.id, isString(event.provider_reference, 200) ? event.provider_reference : null]);
    }
    await c.query('COMMIT'); send(res, 200, { received: true });
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}

async function googleSession(req, res) {
  const b = await body(req); if (b.provider !== 'google' || !isString(b.identity_token, 16000)) return send(res, 400, { error: 'invalid_request' });
  let ticket; try { ticket = await google.verifyIdToken({ idToken: b.identity_token, audience: env.GOOGLE_WEB_CLIENT_ID }); } catch { return send(res, 401, { error: 'identity_rejected' }); }
  const p = ticket.getPayload(); if (!p?.sub || !p.email || p.email_verified !== true) return send(res, 401, { error: 'identity_rejected' });
  const c = await pool.connect(); try { await c.query('BEGIN');
    const q = await c.query(`INSERT INTO accounts(email,google_subject) VALUES($1,$2) ON CONFLICT(google_subject) DO UPDATE SET email=COALESCE(accounts.email,EXCLUDED.email) RETURNING id`, [p.email.toLowerCase(), p.sub]);
    const grant = await issueSession(c, q.rows[0].id); await c.query('COMMIT'); send(res, 200, grant);
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}
async function otpRequest(req, res) {
  const b = await body(req); const email = typeof b.email === 'string' ? b.email.trim().toLowerCase() : '';
  if (!validEmail(email)) return send(res, 400, { error: 'invalid_email' });
  const recent = await pool.query(`SELECT count(*)::int AS n FROM otp_challenges WHERE email=$1 AND created_at > now()-interval '1 hour'`, [email]);
  if (recent.rows[0].n >= 5) return send(res, 429, { error: 'rate_limited' });
  const code = String(randomInt(0, 1000000)).padStart(6, '0'); const id = randomUUID(); const expires = epoch() + otpTtl;
  const digest = otpDigest(id, email, code);
  await pool.query('INSERT INTO otp_challenges(id,email,code_hmac,expires_at) VALUES($1,$2,$3,$4)', [id, email, digest, expires]);
  try { await mailer.sendMail({ from: env.SMTP_FROM, to: email, subject: 'Kode verifikasi KeeyX', text: `Kode verifikasi KeeyX: ${code}\nBerlaku ${Math.floor(otpTtl/60)} menit. Jangan bagikan kode ini.` }); }
  catch { await pool.query('DELETE FROM otp_challenges WHERE id=$1', [id]); return send(res, 503, { error: 'delivery_unavailable' }); }
  send(res, 200, { challenge_id: id, expires_at: expires });
}
async function otpVerify(req, res) {
  const b = await body(req); if (!isString(b.challenge_id, 256) || !/^\d{6,8}$/.test(b.code || '')) return send(res, 400, { error: 'invalid_request' });
  const c = await pool.connect(); try { await c.query('BEGIN');
    const q = await c.query('SELECT * FROM otp_challenges WHERE id=$1 FOR UPDATE', [b.challenge_id]); const ch = q.rows[0];
    if (!ch || ch.consumed_at || Number(ch.expires_at) < epoch() || ch.attempts >= otpMax) { await c.query('ROLLBACK'); return send(res, 401, { error: 'challenge_invalid' }); }
    const expected = Buffer.from(ch.code_hmac); const actual = Buffer.from(otpDigest(ch.id, ch.email, b.code));
    if (expected.length !== actual.length || !timingSafeEqual(expected, actual)) { await c.query('UPDATE otp_challenges SET attempts=attempts+1 WHERE id=$1', [ch.id]); await c.query('COMMIT'); return send(res, 401, { error: 'code_invalid' }); }
    await c.query('UPDATE otp_challenges SET consumed_at=now() WHERE id=$1', [ch.id]);
    const a = await c.query('INSERT INTO accounts(email) VALUES($1) ON CONFLICT(email) DO UPDATE SET email=EXCLUDED.email RETURNING id', [ch.email]);
    const grant = await issueSession(c, a.rows[0].id); await c.query('COMMIT'); send(res, 200, grant);
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}
async function refresh(req, res) {
  const b = await body(req); if (!isString(b.refresh_token, 8192)) return send(res, 400, { error: 'invalid_request' });
  const hash = sha(b.refresh_token); const c = await pool.connect(); try { await c.query('BEGIN');
    const q = await c.query('SELECT * FROM sessions WHERE refresh_hash=$1 FOR UPDATE', [hash]); const s = q.rows[0];
    if (!s || s.revoked_at || Number(s.refresh_expires_at) < epoch()) { await c.query('ROLLBACK'); return send(res, 401, { error: 'refresh_rejected' }); }
    await c.query('UPDATE sessions SET revoked_at=now() WHERE id=$1', [s.id]); const grant = await issueSession(c, s.account_id); await c.query('COMMIT'); send(res, 200, grant);
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}
async function logout(req, res) {
  const b = await body(req); const auth = bearer(req); const tokens = [auth, b.access_token, b.refresh_token].filter(x => isString(x, 8192));
  if (!tokens.length) return send(res, 400, { error: 'token_required' });
  await pool.query('UPDATE sessions SET revoked_at=now() WHERE access_hash=ANY($1::text[]) OR refresh_hash=ANY($1::text[])', [tokens.map(sha)]);
  send(res, 200, { revoked: true });
}
async function entitlement(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query('SELECT vip_active,vip_expires_at FROM accounts WHERE id=$1', [account.id]); const row = q.rows[0];
  const active = !!row?.vip_active && Number(row.vip_expires_at) > epoch(); const expiry = Math.max(1, Number(row?.vip_expires_at || 1));
  const payload = `keeyx-vip-v1\n${account.id}\n${active ? 'true' : 'false'}\n${expiry}`;
  const signer = createSign('RSA-SHA256'); signer.update(payload, 'utf8'); signer.end();
  send(res, 200, { account_id: account.id, active, expires_at: expiry, signature: signer.sign(vipPrivateKey, 'base64') });
}
async function authenticatedAccount(req) {
  const token = bearer(req); if (!token || token.length > 8192) return null;
  const q = await pool.query(`SELECT a.id FROM sessions s JOIN accounts a ON a.id=s.account_id WHERE s.access_hash=$1 AND s.revoked_at IS NULL AND s.access_expires_at>$2 LIMIT 1`, [sha(token), epoch()]);
  return q.rows[0] || null;
}
async function issueSession(client, accountId) {
  const access = randomToken(), refreshToken = randomToken(); const now = epoch(); const expires = now + accessTtl; const refreshExpiry = now + refreshDays*86400;
  await client.query(`INSERT INTO sessions(account_id,access_hash,refresh_hash,access_expires_at,refresh_expires_at) VALUES($1,$2,$3,$4,$5)`, [accountId, sha(access), sha(refreshToken), expires, refreshExpiry]);
  return { account_id: accountId, access_token: access, refresh_token: refreshToken, expires_at: expires };
}
function otpDigest(id,email,code){return createHmac('sha256',env.OTP_HMAC_SECRET).update(`${id}\n${email}\n${code}`).digest('hex');}
function setHeaders(res){res.setHeader('Content-Type','application/json; charset=utf-8');res.setHeader('Cache-Control','no-store');res.setHeader('X-Content-Type-Options','nosniff');res.setHeader('Referrer-Policy','no-referrer');res.setHeader('Vary','Origin');}
function send(res,status,obj){res.writeHead(status).end(JSON.stringify(obj));}
async function rawBody(req){const chunks=[];let size=0;for await(const chunk of req){size+=chunk.length;if(size>20000)throw new Error('body too large');chunks.push(chunk);}return Buffer.concat(chunks);}
async function body(req){const raw=await rawBody(req);try{return JSON.parse(raw.toString('utf8')||'{}');}catch{return {};}}
function bearer(req){const h=req.headers.authorization||'';return h.startsWith('Bearer ')?h.slice(7):null;}
function randomToken(){return randomBytes(32).toString('base64url');}
function randomUUID(){return randomBytes(16).toString('hex');}
function randomInt(min,max){return randomBytes(4).readUInt32BE(0)%(max-min)+min;}
function sha(v){return createHash('sha256').update(v).digest('hex');}
function epoch(){return Math.floor(Date.now()/1000);}
function isString(v,max){return typeof v==='string'&&v.length>0&&v.length<=max&&!/[\r\n]/.test(v);}
function validEmail(v){return v.length<=254&&/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v);}
function clampInt(v,def,min,max){const n=Number(v??def);return Number.isInteger(n)&&n>=min&&n<=max?n:def;}
process.on('SIGTERM',()=>{server.close(()=>pool.end().finally(()=>process.exit(0)));});
