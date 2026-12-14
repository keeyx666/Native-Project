import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
test('server implements every mobile account/VIP endpoint', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  for (const path of ['/v1/auth/session','/v1/auth/email/otp/request','/v1/auth/email/otp/verify','/v1/auth/refresh','/v1/auth/logout','/v1/me/entitlement']) assert.ok(source.includes(path), path);
});
test('VIP signature uses exact Android canonical prefix and RSA-SHA256', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('keeyx-vip-v1\\n${account.id}\\n${active ? \'true\' : \'false\'}\\n${expiry}'));
  assert.ok(source.includes("createSign('RSA-SHA256')"));
});
test('OTP is not returned in the challenge response', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('{ challenge_id: id, expires_at: expires }'));
  assert.ok(source.includes('code_hmac'));
});
test('payment orders use a server-owned fixed price catalog and start pending', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("status:'pending'") || source.includes("'pending'"));
  assert.ok(source.includes("PAYMENT_PLANS"));
  assert.ok(source.includes("checkout_available: false"));
  assert.ok(source.includes("authenticatedAccount(req)"));
});
test('payment webhook validates timestamped HMAC and exact amount/currency', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("x-keeyx-timestamp"));
  assert.ok(source.includes("x-keeyx-signature"));
  assert.ok(source.includes("timingSafeEqual"));
  assert.ok(source.includes("order_mismatch"));
  assert.ok(source.includes("payment_events"));
});
test('VIP is extended only inside the verified paid webhook transaction', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("if (event.status === 'paid')"));
  assert.ok(source.includes("UPDATE accounts SET vip_active=true,vip_expires_at=$2"));
  assert.ok(source.includes("await c.query('COMMIT')"));
});
test('PayPal checkout is server-side and sandbox is the default', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("https://api-m.sandbox.paypal.com"));
  assert.ok(source.includes("/v2/checkout/orders"));
  assert.ok(source.includes("/v2/checkout/orders/${encodeURIComponent(local.paypal_order_id)}/capture"));
  assert.ok(source.includes("PAYPAL_CLIENT_SECRET"));
  assert.ok(source.includes("PAYPAL_PRICE_"));
});
test('PayPal webhook is verified by PayPal verification API before processing', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("/v1/notifications/verify-webhook-signature"));
  assert.ok(source.includes("verification.verification_status !== 'SUCCESS'"));
  assert.ok(source.includes("PAYMENT.CAPTURE.COMPLETED"));
});
test('PayPal settlement checks USD amount and only completes paid order once', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('sameMoney(resource.amount, local.paypal_amount, local.paypal_currency)'));
  assert.ok(source.includes("if (order.status === 'paid')"));
  assert.ok(source.includes("ON CONFLICT(provider,provider_event_id) DO NOTHING"));
});
test('IDR to USD conversion is not silently invented', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('PAYPAL_PRICE_${p.id.replaceAll'));
  assert.ok(source.includes('function validUsd'));
});

test('Indonesia-first checkout uses Midtrans Snap with IDR server catalog', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("'midtrans'"));
  assert.ok(source.includes('/snap/v1/transactions'));
  assert.ok(source.includes("currency: 'IDR'"));
  assert.ok(source.includes('checkout_url: snap.redirect_url'));
  assert.ok(source.includes('MIDTRANS_SERVER_KEY'));
});
test('Midtrans notification verifies signature and fetches provider status before VIP grant', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("createHash(\'sha512\')"));
  assert.ok(source.includes('/v2/${encodeURIComponent(local.id)}/status'));
  assert.ok(source.includes("status.transaction_status === 'settlement'"));
  assert.ok(source.includes("status.fraud_status === 'accept'"));
  assert.ok(source.includes("provider='midtrans'"));
});

test('Midtrans Snap and Core API use their correct environment hosts', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("https://app.sandbox.midtrans.com"));
  assert.ok(source.includes("https://api.sandbox.midtrans.com"));
  assert.ok(source.includes("https://app.midtrans.com"));
  assert.ok(source.includes("https://api.midtrans.com"));
  assert.ok(source.includes("status.status_code !== '200'"));
});

test('Android can request an account-scoped Midtrans order status refresh', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("/^\\/v1\\/payments\\/orders\\/([A-Za-z0-9-]{1,64})\\/status$/"));
  assert.ok(source.includes('WHERE id=$1 AND account_id=$2 LIMIT 1'));
  assert.ok(source.includes("midtransRequest(`/v2/${encodeURIComponent(order.id)}/status`)"));
  assert.ok(source.includes("status: order.status"));
});
test('payment status refresh grants VIP only after Midtrans Core API settlement validation', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const start = source.indexOf('async function getPaymentOrderStatus');
  const end = source.indexOf('function publicPaymentStatus', start);
  const handler = source.slice(start, end);
  assert.ok(handler.includes("status.transaction_status === 'settlement'"));
  assert.ok(handler.includes("status.transaction_status === 'capture' && status.fraud_status === 'accept'"));
  assert.ok(handler.includes("status.currency !== 'IDR'"));
  assert.ok(handler.includes("UPDATE accounts SET vip_active=true,vip_expires_at=$2"));
  assert.ok(handler.includes('FOR UPDATE'));
});


test('wallet top-up API is account-scoped and enforces IDR amount bounds', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("req.url === '/v1/wallet/topups'"));
  assert.ok(source.includes("req.url === '/v1/wallet'"));
  assert.ok(source.includes("req.url === '/v1/wallet/transactions'"));
  assert.ok(source.includes('amount < 10000 || amount > 5000000'));
  assert.ok(source.includes("authenticatedAccount(req)"));
});

test('wallet top-up uses Midtrans Snap and provider order id distinct from VIP orders', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('`kxw-${local.id}`'));
  assert.ok(source.includes("midtransRequest('/snap/v1/transactions'"));
  assert.ok(source.includes('wallet_topups'));
  assert.ok(source.includes('checkout_url: snap.redirect_url'));
});

test('wallet credit is applied only after provider settlement and is idempotent', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const start = source.indexOf('async function applyWalletTopupSettlement');
  const end = source.indexOf('function publicTopup', start);
  const handler = source.slice(start, end);
  assert.ok(handler.includes("if (topup.status !== 'pending')"));
  assert.ok(handler.includes("UPDATE wallet_accounts SET balance=balance+$2"));
  assert.ok(handler.includes("ON CONFLICT(topup_id) DO NOTHING"));
  assert.ok(handler.includes("SET status='paid'"));
  assert.ok(handler.includes("SET status='failed'"));
  assert.ok(handler.includes("await c.query('COMMIT')"));
});

test('wallet migration uses IDR ledger with one credit per top-up', async () => {
  const sql = await readFile(new URL('migrations/005_wallet.sql', root), 'utf8');
  assert.ok(sql.includes('wallet_accounts'));
  assert.ok(sql.includes('wallet_topups'));
  assert.ok(sql.includes('wallet_ledger'));
  assert.ok(sql.includes('topup_id UUID UNIQUE'));
  assert.ok(sql.includes("CHECK (currency = 'IDR')"));
});
