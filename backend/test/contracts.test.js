import test from 'node:test';
import vm from 'node:vm';
import assert from 'node:assert/strict';
import { readFile, mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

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

test('OTP issuance and verification both require the persistent HMAC secret', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const requestStart = source.indexOf('async function otpRequest');
  const verifyStart = source.indexOf('async function otpVerify');
  const refreshStart = source.indexOf('async function refresh', verifyStart);
  assert.ok(requestStart >= 0 && verifyStart > requestStart && refreshStart > verifyStart);
  const request = source.slice(requestStart, verifyStart);
  const verify = source.slice(verifyStart, refreshStart);
  const guard = "if (!env.OTP_HMAC_SECRET) return send(res, 503, { error: 'otp_secret_not_configured' });";
  assert.ok(request.includes(guard), 'OTP issuance fails closed without the persistent secret');
  assert.ok(verify.includes(guard), 'OTP verification fails closed without the persistent secret');
  assert.ok(request.includes('INSERT INTO otp_challenges(id,email,code_hmac,expires_at)'));
  assert.ok(!/INSERT INTO otp_challenges\([^)]*\bcode\b/.test(request), 'raw OTP must never be stored');
});

test('OTP verification logs distinguish invalid codes from invalid challenges without PII', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const verifyStart = source.indexOf('async function otpVerify');
  const refreshStart = source.indexOf('async function refresh', verifyStart);
  const verify = source.slice(verifyStart, refreshStart);
  assert.ok(verify.includes("reason: 'challenge_invalid'"));
  assert.ok(verify.includes("reason: 'code_invalid'"));
  const rejectionLogs = verify.match(/console\.warn\('otp_verify_rejected', \{[\s\S]*?\}\);/g) || [];
  assert.equal(rejectionLogs.length, 2, 'both OTP rejection paths should have bounded safe diagnostics');
  for (const entry of rejectionLogs) {
    assert.doesNotMatch(entry, /\b(email|challenge_id|otp|code)\s*:/i);
  }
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
  assert.ok(source.includes('MIDTRANS_SIGNATURE_SECRET_KEY'));
  assert.ok(source.includes('env.MIDTRANS_SIGNATURE_SECRET_KEY'));
  assert.ok(source.includes('env.MIDTRANS_SERVER_KEY && env.MIDTRANS_CLIENT_KEY && env.MIDTRANS_SIGNATURE_SECRET_KEY'));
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

test('new Wallet top-ups use manual bank transfer and do not call Midtrans', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const start = source.indexOf('async function createWalletTopup');
  const end = source.indexOf('async function createWalletVipPurchase', start);
  const handler = source.slice(start, end);
  assert.ok(source.includes("req.url === '/v1/wallet/topup-instructions'"));
  assert.ok(handler.includes('manualTopupConfigured()'));
  assert.ok(handler.includes("VALUES($1,$2,'IDR','pending','manual'"));
  assert.ok(handler.includes('manual_payment_reference'));
  assert.ok(!handler.includes('midtransRequest'));
  assert.ok(handler.includes('duplicate_payment_reference'));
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

test('wallet VIP purchase is authenticated and uses server-owned VIP catalog', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("req.url === '/v1/wallet/vip-purchases'"));
  const start = source.indexOf('async function createWalletVipPurchase');
  const end = source.indexOf('function publicWalletVipPurchase', start);
  const handler = source.slice(start, end);
  assert.ok(handler.includes('authenticatedAccount(req)'));
  assert.ok(handler.includes("getVipPlan(b.plan_id)"));
  assert.ok(handler.includes("req.headers['idempotency-key']"));
});
test('wallet VIP purchase locks purchase, wallet and account and commits debit plus entitlement atomically', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const start = source.indexOf('async function createWalletVipPurchase');
  const end = source.indexOf('function publicWalletVipPurchase', start);
  const handler = source.slice(start, end);
  assert.ok(handler.includes('FOR UPDATE'));
  assert.ok(handler.includes('insufficient_balance'));
  assert.ok(handler.includes('UPDATE wallet_accounts SET balance=balance-$2'));
  assert.ok(handler.includes("entry_type,amount,currency,description) VALUES($1,$2,'debit'"));
  assert.ok(handler.includes('UPDATE accounts SET vip_active=true,vip_expires_at=$2'));
  assert.ok(handler.includes("await c.query('COMMIT')"));
});
test('wallet VIP purchase migration makes account idempotency and ledger debit unique', async () => {
  const sql = await readFile(new URL('migrations/006_wallet_vip_purchase.sql', root), 'utf8');
  assert.ok(sql.includes('UNIQUE(account_id, idempotency_key)'));
  assert.ok(sql.includes('vip_purchase_id UUID UNIQUE'));
  assert.ok(sql.includes("CHECK (currency = 'IDR')"));
});

test('admin API routes require authenticated allowlisted admin identity', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  for (const route of ['/v1/admin/overview','/v1/admin/orders','/v1/admin/accounts','/v1/admin/catalog','/v1/admin/promotions']) assert.ok(source.includes(route));
  assert.ok(source.includes('ADMIN_EMAILS'));
  assert.ok(source.includes("send(res, 403, { error: 'admin_forbidden' })"));
});
test('admin catalog controls the same server-side VIP plan price lookup used by checkout', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('async function getVipPlan(id)'));
  assert.ok(source.includes('const plan = await getVipPlan(b.plan_id)'));
  assert.ok(source.includes('UPDATE vip_catalog SET amount=$2'));
  assert.ok(source.includes("const cappedAmount = r.plan_id === 'vip-365d' ? Math.min(storedAmount, 1200000) : storedAmount;"));
  assert.ok(source.includes('Math.round(cappedAmount * (1 - (Number(r.discount_percent || 0) / 100)))'));
});
test('admin promotion and manual VIP actions are time-bounded and audited', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('async function saveAdminPromotion'));
  assert.ok(source.includes('discount<0||discount>80'));
  assert.ok(source.includes('async function adminSetVip'));
  assert.ok(source.includes('vip.approval_requested'));
  assert.ok(source.includes('admin_audit_log'));
});
test('annual VIP plan is capped at IDR 1.2 million in seed, migration, public catalog and purchase lookup', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("{ id: 'vip-365d', days: 365, amount: 1200000 }"));
  const publicCatalog = source.slice(source.indexOf('async function paymentPlans'), source.indexOf('async function createPaymentOrder'));
  assert.match(publicCatalog, /r\.plan_id === 'vip-365d' \? Math\.min\(storedAmount, 1200000\)/);
  const purchaseLookup = source.slice(source.indexOf('async function getVipPlan'), source.indexOf('async function createPaymentOrder'));
  assert.match(purchaseLookup, /row\.id === 'vip-365d' \? Math\.min\(storedAmount, 1200000\)/);
  const migration = await readFile(new URL('migrations/054_vip_annual_price_cap.sql', root), 'utf8');
  assert.match(migration, /UPDATE vip_catalog\s+SET amount\s*=\s*1200000,\s*updated_at\s*=\s*now\(\)\s+WHERE plan_id\s*=\s*'vip-365d'/);
  const constraint = await readFile(new URL('migrations/055_vip_annual_price_constraint.sql', root), 'utf8');
  assert.match(constraint, /CHECK \(plan_id <> 'vip-365d' OR amount <= 1200000\)/);
});

test('admin catalog API rejects annual VIP prices above IDR 1.2 million', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const start = source.indexOf('async function updateAdminCatalog');
  const end = source.indexOf('async function adminPromotions', start);
  assert.ok(start >= 0 && end > start);
  const handler = source.slice(start, end);
  assert.match(handler, /item\.id === 'vip-365d' && item\.amount > 1200000/);
});

test('admin migration seeds the seven approved IDR plans and audit log', async () => {
  const sql = await readFile(new URL('migrations/007_admin_console.sql', root), 'utf8');
  for (const id of ['vip-7d','vip-14d','vip-30d','vip-90d','vip-120d','vip-180d','vip-365d']) assert.ok(sql.includes(id));
  assert.ok(sql.includes('admin_audit_log'));
  assert.ok(sql.includes('vip_promotions'));
});

test('admin dashboard is served from same-origin static assets with restrictive policy', async () => {
  const { readFile } = await import('node:fs/promises');
  const root = new URL('../admin/', import.meta.url);
  const html = await readFile(new URL('index.html', root), 'utf8');
  const js = await readFile(new URL('admin.js', root), 'utf8');
  assert.doesNotThrow(() => new vm.Script(js), 'admin.js must parse before deployment');
  const css = await readFile(new URL('admin.css', root), 'utf8');
  const server = await readFile(new URL('../src/server.js', import.meta.url), 'utf8');
  assert.match(server, /includes\(req\.url\)/);
  assert.match(server, /Content-Security-Policy/);
  assert.match(html, /\/admin\/admin\.js/);
  assert.match(html, /id="adminEmail"/);
  assert.match(html, /id="emailOtp"/);
  assert.match(html, /id="requestEmailOtp"/);
  assert.match(html, /id="verifyEmailOtp"/);
  assert.match(js, /\/v1\/auth\/email\/otp\/request/);
  assert.match(js, /\/v1\/auth\/email\/otp\/verify/);
  assert.match(js, /accessToken=d\.access_token/);
  assert.match(js, /Authorization:`Bearer \$\{accessToken\}`/);
  assert.doesNotMatch(js, /localStorage|sessionStorage/);
  assert.match(js, /\/v1\/admin\/catalog/);
  assert.match(js, /\/v1\/admin\/promotions/);
  assert.ok(css.length > 1000);
});

test('admin audit viewer is authenticated and bounded to at most 100 records', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("req.url.startsWith('/v1/admin/audit')"));
  assert.ok(source.includes('async function adminAuditLog'));
  assert.ok(source.includes('Math.min(100'));
  assert.ok(source.includes("await requireAdmin(req,res,'auditor')"));
});
test('manual VIP changes require a second distinct admin approval', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const handler = source.slice(source.indexOf('async function adminSetVip'), source.indexOf('async function googleSession'));
  assert.ok(handler.includes('approval_required:true'));
  assert.ok(handler.includes('independent_approver_required'));
  assert.ok(handler.includes("status='approved'"));
  assert.ok(handler.includes('vip.change_approved'));
  const migration = await readFile(new URL('migrations/008_admin_approvals.sql', root), 'utf8');
  assert.ok(migration.includes('admin_action_approvals'));
  assert.ok(migration.includes("CHECK (action IN ('grant','revoke'))"));
});
test('admin dashboard exposes approval queue and audit log viewer', async () => {
  const html = await readFile(new URL('../admin/index.html', import.meta.url), 'utf8');
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(html.includes('tab-approvals'));
  assert.ok(html.includes('tab-audit'));
  assert.ok(js.includes("api('/v1/admin/approvals')"));
  assert.ok(js.includes("api('/v1/admin/audit?limit=50')"));
});

test('admin APIs require encrypted TOTP and role-based authorization', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("req.headers['x-keeyx-admin-totp']"));
  assert.ok(source.includes("createCipheriv('aes-256-gcm'"));
  assert.ok(source.includes("createDecipheriv('aes-256-gcm'"));
  assert.ok(source.includes('admin_role_insufficient'));
  assert.ok(source.includes('admin_mfa_required'));
  assert.ok(source.includes("async function adminMfaSetup"));
  assert.ok(source.includes("async function adminMfaConfirm"));
  const migration = await readFile(new URL('migrations/009_admin_mfa_roles.sql', root), 'utf8');
  assert.ok(migration.includes('admin_security'));
  const dashboard = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(dashboard.includes('X-KeeyX-Admin-TOTP'));
});

test('admin staff management is server-allowlisted, role-gated and audited', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("'/v1/admin/staff'"));
  assert.ok(source.includes("requireAdmin(req,res,'owner')"));
  assert.ok(source.includes('staff_must_be_server_allowlisted'));
  assert.ok(source.includes('admin.staff.disabled'));
  assert.ok(source.includes('cannot_demote_or_disable_self'));
});


test('admin security monitoring records denied access and rate limits requests', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('async function recordSecurityEvent'));
  assert.ok(source.includes('admin.rate_limited'));
  assert.ok(source.includes('admin.mfa_denied'));
  assert.ok(source.includes('admin.allowlist_denied'));
  assert.ok(source.includes('admin_rate_limits'));
  assert.ok(source.includes("'/v1/admin/security/events'"));
  const migration = await readFile(new URL('migrations/011_admin_security_monitoring.sql', root), 'utf8');
  assert.ok(migration.includes('admin_security_events'));
  assert.ok(migration.includes('ip_hash'));
  assert.ok(migration.includes('admin_rate_limits'));
});

test('admin dashboard exposes security monitoring to auditor-gated API', async () => {
  const html = await readFile(new URL('../admin/index.html', import.meta.url), 'utf8');
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(html.includes('tab-security'));
  assert.ok(js.includes("api('/v1/admin/security/events?limit=75')"));
  assert.ok(source.includes("requireAdmin(req,res,'auditor')"));
});


test('security alert center exposes owner-controlled thresholds and incident workflow', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  for (const route of ["/v1/admin/security/alerts", "/v1/admin/security/alerts/config", "/v1/admin/security/incidents"]) assert.ok(source.includes(route));
  assert.ok(source.includes('async function updateAdminSecurityAlertConfig'));
  assert.ok(source.includes("requireAdmin(req,res,'owner')"));
  assert.ok(source.includes("requireAdmin(req,res,'operator')"));
  assert.ok(source.includes('admin_alert_outbox'));
  assert.ok(source.includes('mailer.sendMail'));
  const migration = await readFile(new URL('migrations/012_admin_security_alerts.sql', root), 'utf8');
  for (const name of ['admin_alert_config','admin_security_incidents','admin_alert_outbox']) assert.ok(migration.includes(name));
});
test('security alert dashboard includes threshold controls and incident actions', async () => {
  const html = await readFile(new URL('../admin/index.html', import.meta.url), 'utf8');
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(html.includes('warningThreshold'));
  assert.ok(html.includes('criticalThreshold'));
  assert.ok(js.includes("/v1/admin/security/alerts/config"));
  assert.ok(js.includes("/v1/admin/security/incidents"));
  assert.ok(js.includes('acknowledge'));
  assert.ok(js.includes('resolve'));
});
test('security alert migration is included in ordered database migration runner', async () => {
  const source = await readFile(new URL('src/migrate.js', root), 'utf8');
  assert.ok(source.includes("'012_admin_security_alerts.sql'"));
});

test('security alert outbox claims bounded batches with PostgreSQL-valid lock ordering', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes('ORDER BY created_at LIMIT 10 FOR UPDATE SKIP LOCKED'));
  assert.ok(!source.includes('ORDER BY created_at FOR UPDATE SKIP LOCKED LIMIT 10'));
  assert.ok(source.includes('attempts<5'));
});

test('database backup encrypts archives and restore requires explicit destructive confirmation', async () => {
  const backup = await readFile(new URL('ops/backup-db.mjs', root), 'utf8');
  const restore = await readFile(new URL('ops/restore-db.mjs', root), 'utf8');
  assert.ok(backup.includes("createCipheriv('aes-256-gcm'"));
  assert.ok(backup.includes("scrypt(pass, salt, 32"));
  assert.ok(backup.includes('BACKUP_RETENTION_COUNT'));
  assert.ok(backup.includes('pg_dump'));
  assert.ok(restore.includes("createDecipheriv('aes-256-gcm'"));
  assert.ok(restore.includes("RESTORE_KEEYX_DATABASE"));
  assert.ok(restore.includes('SHA-256 verification failed'));
  assert.ok(restore.includes('pg_restore'));
});

test('backup and restore commands are exposed as operator scripts', async () => {
  const pkg = JSON.parse(await readFile(new URL('package.json', root), 'utf8'));
  assert.equal(pkg.scripts.backup, 'node ops/backup-db.mjs');
  assert.equal(pkg.scripts.restore, 'node ops/restore-db.mjs');
});

test('storage capacity report calculates projections and cost without destructive operations', async () => {
  const source = await readFile(new URL('ops/storage-report.mjs', root), 'utf8');
  assert.ok(source.includes('projected_utilization_percent'));
  assert.ok(source.includes('estimated_monthly_cost'));
  assert.ok(source.includes("capacity_status: capacityBytes === null ? 'unknown'"));
  assert.ok(source.includes('never deletes backup objects'));
  assert.ok(!source.includes('unlink('));
  assert.ok(!source.includes('rm('));
});

test('storage report command is exposed to operators', async () => {
  const pkg = JSON.parse(await readFile(new URL('package.json', root), 'utf8'));
  assert.equal(pkg.scripts['storage:report'], 'node ops/storage-report.mjs');
});

test('storage estimates flag capacity risk and calculate monthly cost', async () => {
  const { estimateStorage } = await import('../ops/storage-report.mjs');
  const result = estimateStorage({ localBytes: 8 * 1024 ** 3, offsiteBytes: 2 * 1024 ** 3, capacityBytes: 12 * 1024 ** 3, costPerGiBMonth: 1000, dailyGrowthBytes: 100 * 1024 ** 2, forecastDays: 30 });
  assert.equal(result.tracked_bytes, 10 * 1024 ** 3);
  assert.equal(result.utilization_percent, 83.33);
  assert.equal(result.estimated_monthly_cost, 10000);
  assert.equal(result.capacity_status, 'projected_full');
});

test('storage estimates report unknown capacity and pricing instead of guessing', async () => {
  const { estimateStorage } = await import('../ops/storage-report.mjs');
  const result = estimateStorage({ localBytes: 1024 });
  assert.equal(result.capacity_status, 'unknown');
  assert.equal(result.utilization_percent, null);
  assert.equal(result.estimated_monthly_cost, null);
});


test('backup storage dashboard is auditor-gated and read-only', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const html = await readFile(new URL('../admin/index.html', import.meta.url), 'utf8');
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(source.includes("'/v1/admin/backup/storage'"));
  assert.ok(source.includes("requireAdmin(req, res, 'auditor')"));
  assert.ok(source.includes('collectStorageReport(env)'));
  assert.ok(html.includes('tab-backup'));
  assert.ok(js.includes("api('/v1/admin/backup/storage')"));
  assert.ok(js.includes('Proyeksi'));
  assert.ok(js.includes('backupStorage()'));
});

test('backup storage dashboard labels unknown cloud and cost data instead of inventing values', async () => {
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(js.includes('Belum dikonfigurasi'));
  assert.ok(js.includes('Belum ada metrik'));
});


test('backup status store validates events and persists latest plus bounded event history', async () => {
  const { recordBackupStatus, readBackupStatusStore, validateBackupStatus } = await import('../ops/backup-status-store.mjs');
  assert.throws(() => validateBackupStatus({ type: 'unknown', status: 'success' }), /invalid_backup_status/);
  const dir = await mkdtemp(join(tmpdir(), 'keeyx-status-'));
  const file = join(dir, 'status.json');
  try {
    await recordBackupStatus({ type: 'scheduler', status: 'success', message: 'backup ok' }, file);
    await recordBackupStatus({ type: 'verification', status: 'failed', message: 'checksum mismatch' }, file);
    const report = await readBackupStatusStore(file);
    assert.equal(report.latest.scheduler.status, 'success');
    assert.equal(report.latest.verification.status, 'failed');
    assert.equal(report.recent_events.length, 2);
    assert.equal(report.recent_events[0].type, 'verification');
  } finally { await rm(dir, { recursive: true, force: true }); }
});

test('backup status API and dashboard are auditor-gated and display operational events', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const html = await readFile(new URL('../admin/index.html', import.meta.url), 'utf8');
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  const pkg = JSON.parse(await readFile(new URL('package.json', root), 'utf8'));
  assert.ok(source.includes("'/v1/admin/backup/status'"));
  assert.ok(source.includes('readBackupStatusStore(env.BACKUP_STATUS_FILE'));
  assert.ok(html.includes('backupOpsStats') && html.includes('backupOpsEvents'));
  assert.ok(js.includes("api('/v1/admin/backup/status')"));
  assert.equal(pkg.scripts['backup:status'], 'node ops/record-backup-status.mjs');
});


test('backup job records running, success, and failure in shared status store', async () => {
  const source = await readFile(new URL('../ops/backup-db.mjs', import.meta.url), 'utf8');
  assert.match(source, /import \{ recordBackupStatus \} from '\.\/backup-status-store\.mjs'/);
  assert.match(source, /type: 'scheduler', status, duration_ms/);
  assert.match(source, /await status\('running'/);
  assert.match(source, /await status\('success'/);
  assert.match(source, /await status\('failed'/);
  assert.match(source, /Backup status store warning/);
});

test('backup verification validates checksum, AES-GCM authentication, and PostgreSQL archive structure', async () => {
  const source = await readFile(new URL('ops/verify-backup.mjs', root), 'utf8');
  const pkg = JSON.parse(await readFile(new URL('package.json', root), 'utf8'));
  assert.ok(source.includes("type: 'verification', status"));
  assert.ok(source.includes("createDecipheriv('aes-256-gcm'"));
  assert.ok(source.includes('Backup SHA-256 verification failed'));
  assert.ok(source.includes("run('pg_restore', ['--list', dump])"));
  assert.ok(source.includes("record('running'"));
  assert.ok(source.includes("record('success'"));
  assert.ok(source.includes("record('failed'"));
  assert.equal(pkg.scripts['backup:verify'], 'node ops/verify-backup.mjs');
});

test('backup verification is read-only and does not restore or delete backup files', async () => {
  const source = await readFile(new URL('ops/verify-backup.mjs', root), 'utf8');
  assert.ok(source.includes("mkdtemp(join(tmpdir(), 'keeyx-verify-'))"));
  assert.ok(source.includes("rm(work, { recursive: true, force: true })"));
  assert.ok(!source.includes('pg_restore\', [\'--clean'));
  assert.ok(!source.includes('unlink('));
});

test('recovery drill records running, success, and failure in shared status store', async () => {
  const source = await readFile(new URL('../ops/recovery-drill.mjs', import.meta.url), 'utf8');
  const pkg = JSON.parse(await readFile(new URL('package.json', root), 'utf8'));
  assert.ok(source.includes("import { recordBackupStatus } from './backup-status-store.mjs'"));
  assert.ok(source.includes("type: 'recovery', status"));
  assert.ok(source.includes("record('running'"));
  assert.ok(source.includes("record('success'"));
  assert.ok(source.includes("record('failed'"));
  assert.ok(source.includes('Isolated recovery drill started'));
  assert.equal(pkg.scripts['backup:recovery-drill'], 'node ops/recovery-drill.mjs');
});

test('recovery drill preserves isolated empty-target safeguards', async () => {
  const source = await readFile(new URL('../ops/recovery-drill.mjs', import.meta.url), 'utf8');
  assert.ok(source.includes("RECOVERY_TARGET_CONFIRM !== 'ISOLATED_EMPTY_RECOVERY_DATABASE'"));
  assert.ok(source.includes('assertRecoveryTarget(process.env.DATABASE_URL || \'\', targetUrl)'));
  assert.ok(source.includes('Recovery database is not empty; refusing to restore'));
  assert.ok(source.includes("'--exit-on-error', '--dbname', targetUrl"));
});

test('recovery drill target validator rejects the production database as its own target', async () => {
  const { assertRecoveryTarget } = await import('../ops/recovery-target.mjs');
  assert.throws(() => assertRecoveryTarget('postgres://user:pass@db.example/prod', 'postgres://user:pass@db.example/prod'), /different database/);
  assert.equal(assertRecoveryTarget('postgres://user:pass@db.example/prod', 'postgres://user:pass@db.example/recovery'), true);
});

test('recovery drill policy validates bounded UTC schedule and safe defaults', async () => {
  const { getRecoveryDrillPolicy } = await import('../ops/recovery-drill-policy.mjs');
  const p = getRecoveryDrillPolicy({});
  assert.equal(p.enabled, false);
  assert.equal(p.interval_days, 30);
  assert.equal(p.utc_hour, 3);
  assert.equal(p.timezone, 'UTC');
  assert.throws(() => getRecoveryDrillPolicy({ RECOVERY_DRILL_INTERVAL_DAYS: '0' }), /RECOVERY_DRILL_INTERVAL_DAYS/);
});

test('recovery drill policy requires enabled schedule, exact UTC minute, and recent verification', async () => {
  const { getRecoveryDrillPolicy, evaluateRecoveryDrillPolicy } = await import('../ops/recovery-drill-policy.mjs');
  const now = new Date('2026-12-14T03:00:00.000Z');
  const policy = getRecoveryDrillPolicy({ RECOVERY_DRILL_SCHEDULE_ENABLED: 'true' });
  assert.deepEqual(evaluateRecoveryDrillPolicy({ policy, now, latest: {} }), { eligible: false, reason: 'recent_backup_verification_required' });
  const latest = { verification: { status: 'success', at: '2026-12-13T23:00:00.000Z' } };
  assert.deepEqual(evaluateRecoveryDrillPolicy({ policy, now, latest }), { eligible: true, reason: 'policy_satisfied' });
  assert.equal(evaluateRecoveryDrillPolicy({ policy, now: new Date('2026-12-14T03:01:00Z'), latest }).reason, 'outside_scheduled_minute');
});

test('recovery drill policy blocks overlap and respects the configured interval', async () => {
  const { getRecoveryDrillPolicy, evaluateRecoveryDrillPolicy } = await import('../ops/recovery-drill-policy.mjs');
  const policy = getRecoveryDrillPolicy({ RECOVERY_DRILL_SCHEDULE_ENABLED: 'true', RECOVERY_DRILL_INTERVAL_DAYS: '14' });
  const now = new Date('2026-12-14T03:00:00Z');
  const verified = { verification: { status: 'success', at: '2026-12-13T23:00:00Z' } };
  assert.equal(evaluateRecoveryDrillPolicy({ policy, now, latest: { ...verified, recovery: { status: 'running' } } }).reason, 'recovery_already_running');
  assert.equal(evaluateRecoveryDrillPolicy({ policy, now, latest: { ...verified, recovery: { status: 'success', at: '2026-12-10T03:00:00Z' } } }).reason, 'interval_not_elapsed');
});

test('recovery scheduler is disabled by default and selects only a successful verified archive', async () => {
  const { getRecoveryDrillPolicy } = await import('../ops/recovery-drill-policy.mjs');
  const { selectVerifiedArchive } = await import('../ops/recovery-drill-scheduler.mjs');
  assert.equal(getRecoveryDrillPolicy({}).enabled, false);
  assert.equal(selectVerifiedArchive({ verification: { status: 'failed', reference: 'keeyx-2026.kxbak' } }), null);
  assert.equal(selectVerifiedArchive({ verification: { status: 'success', reference: '../keeyx-2026.kxbak' } }), null);
  assert.equal(selectVerifiedArchive({ verification: { status: 'success', reference: 'keeyx-2026T030000Z.kxbak' } }), 'keeyx-2026T030000Z.kxbak');
});

test('recovery scheduler evaluates policy, requires a verified archive, and locks concurrent runs', async () => {
  const source = await readFile(new URL('../ops/recovery-drill-scheduler.mjs', import.meta.url), 'utf8');
  const pkg = JSON.parse(await readFile(new URL('package.json', root), 'utf8'));
  assert.ok(source.includes('evaluateRecoveryDrillPolicy'));
  assert.ok(source.includes("'wx'"));
  assert.ok(source.includes("'scheduler_already_running'"));
  assert.ok(source.includes("'recovery-drill.mjs'"));
  assert.ok(source.includes('selectVerifiedArchive'));
  assert.equal(pkg.scripts['backup:recovery-scheduler'], 'node ops/recovery-drill-scheduler.mjs');
});


test('recovery scheduler writes running, skipped, success, and failure telemetry to shared status store', async () => {
  const source = await readFile(new URL('../ops/recovery-drill-scheduler.mjs', import.meta.url), 'utf8');
  const store = await readFile(new URL('../ops/backup-status-store.mjs', import.meta.url), 'utf8');
  const dashboard = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(store.includes("'recovery_scheduler'"));
  assert.ok(source.includes("type: 'recovery_scheduler'"));
  assert.ok(source.includes("report('running'"));
  assert.ok(source.includes("report('skipped'"));
  assert.ok(source.includes("exitCode === 0 ? 'success' : 'failed'"));
  assert.ok(dashboard.includes("['recovery_scheduler','Recovery Scheduler']"));
});


test('failed backup operations enqueue deduplicated operational alerts', async () => {
  const { enqueueBackupFailureAlert } = await import('../ops/backup-alerts.mjs');
  const dir = await mkdtemp(join(tmpdir(), 'keeyx-alert-test-'));
  const file = join(dir, 'status.json');
  const event = { type: 'verification', status: 'failed', at: '2026-12-14T10:00:00.000Z', reference: 'keeyx-test.kxbak', message: 'checksum mismatch' };
  try {
    const alertFile = await enqueueBackupFailureAlert(event, file);
    await enqueueBackupFailureAlert(event, file);
    const state = JSON.parse(await readFile(alertFile, 'utf8'));
    assert.equal(state.alerts.length, 1);
    assert.equal(state.alerts[0].status, 'pending');
    assert.equal(state.alerts[0].type, 'verification');
  } finally { await rm(dir, { recursive: true, force: true }); }
});

test('backup status store queues alerts on failure without exposing SMTP secrets', async () => {
  const source = await readFile(new URL('../ops/backup-status-store.mjs', import.meta.url), 'utf8');
  const alerts = await readFile(new URL('../ops/backup-alerts.mjs', import.meta.url), 'utf8');
  const pkg = JSON.parse(await readFile(new URL('package.json', root), 'utf8'));
  assert.ok(source.includes('enqueueBackupFailureAlert(event, file)'));
  assert.ok(source.includes("event.status === 'failed'"));
  assert.ok(alerts.includes('BACKUP_ALERT_EMAILS'));
  assert.ok(alerts.includes('attempts < 5'));
  assert.ok(!alerts.includes('DATABASE_URL'));
  assert.equal(pkg.scripts['backup:alerts:dispatch'], 'node ops/backup-alerts.mjs');
});

test('backup alert dispatcher reports unconfigured delivery without losing pending alerts', async () => {
  const { dispatchBackupFailureAlerts } = await import('../ops/backup-alerts.mjs');
  const dir = await mkdtemp(join(tmpdir(), 'keeyx-alert-pending-'));
  const statusFile = join(dir, 'status.json');
  try {
    const { enqueueBackupFailureAlert } = await import('../ops/backup-alerts.mjs');
    await enqueueBackupFailureAlert({ type: 'recovery', status: 'failed', at: '2026-12-14T11:00:00.000Z', message: 'restore failed' }, statusFile);
    const result = await dispatchBackupFailureAlerts({ BACKUP_STATUS_FILE: statusFile });
    assert.equal(result.delivery, 'not_configured');
    assert.equal(result.pending, 1);
  } finally { await rm(dir, { recursive: true, force: true }); }
});

test('backup alert queue exposes bounded sanitized operational history and summary', async () => {
  const { enqueueBackupFailureAlert, readBackupAlertQueue } = await import('../ops/backup-alerts.mjs');
  const dir = await mkdtemp(join(tmpdir(), 'keeyx-alert-read-'));
  const statusFile = join(dir, 'status.json');
  try {
    await enqueueBackupFailureAlert({ type: 'scheduler', status: 'failed', at: '2026-12-14T12:00:00.000Z', message: 'backup failed' }, statusFile);
    const result = await readBackupAlertQueue({ BACKUP_STATUS_FILE: statusFile });
    assert.deepEqual(result.summary, { pending: 1, sent: 0, exhausted: 0 });
    assert.equal(result.alerts[0].type, 'scheduler');
    assert.equal(result.alerts[0].status, 'pending');
  } finally { await rm(dir, { recursive: true, force: true }); }
});

test('admin backup alert history is protected by auditor authorization and audited', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("req.url === '/v1/admin/backup/alerts'"));
  assert.ok(source.includes("requireAdmin(req, res, 'auditor')"));
  assert.ok(source.includes("'backup.alerts.viewed'"));
  assert.ok(source.includes('readBackupAlertQueue(env)'));
});

test('backup dashboard renders pending, sent, exhausted alert queue states', async () => {
  const html = await readFile(new URL('../admin/index.html', import.meta.url), 'utf8');
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(html.includes('backupAlertStats'));
  assert.ok(html.includes('backupAlertEvents'));
  assert.ok(js.includes("api('/v1/admin/backup/alerts')"));
  assert.ok(js.includes('a.summary.exhausted'));
});

test('backup alert dispatcher moves repeatedly undeliverable alerts to exhausted state', async () => {
  const source = await readFile(new URL('../ops/backup-alerts.mjs', import.meta.url), 'utf8');
  assert.ok(source.includes("item.status = 'exhausted'"));
  assert.ok(source.includes('item.attempts >= 5'));
});

test('backup alert dashboard supports status filtering without changing server queue state', async () => {
  const html = await readFile(new URL('../admin/index.html', import.meta.url), 'utf8');
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(html.includes('backupAlertFilter'));
  assert.ok(html.includes('backupAlertRefresh'));
  assert.ok(js.includes("rows.filter(x=>x.status===filter)"));
  assert.ok(js.includes("api('/v1/admin/backup/alerts')"));
});

test('backup alert dashboard displays delivery timestamps and last SMTP error safely', async () => {
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(js.includes("['Terkirim',x=>x.sent_at"));
  assert.ok(js.includes("['Error terakhir',x=>esc(x.last_error||'—')]"));
  assert.ok(js.includes('alerts.generated_at'));
});

test('backup alert dashboard escapes all alert metadata before rendering', async () => {
  const js = await readFile(new URL('../admin/admin.js', import.meta.url), 'utf8');
  assert.ok(js.includes("['Referensi',x=>esc(x.reference||'—')]"));
  assert.ok(js.includes("['Pesan',x=>esc(x.message||'—')]"));
  assert.ok(js.includes("['Error terakhir',x=>esc(x.last_error||'—')]"));
});


test('GM balance and ledger endpoints are authenticated and account-scoped', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("req.url === '/v1/gm'"));
  assert.ok(source.includes("req.url === '/v1/gm/ledger'"));
  const balanceHandler = source.slice(source.indexOf('async function getGmAccount'), source.indexOf('async function listGmLedger'));
  const ledgerHandler = source.slice(source.indexOf('async function listGmLedger'), source.indexOf('async function createWalletTopup'));
  assert.ok(balanceHandler.includes('authenticatedAccount(req)'));
  assert.ok(balanceHandler.includes('WHERE account_id=$1'));
  assert.ok(ledgerHandler.includes('authenticatedAccount(req)'));
  assert.ok(ledgerHandler.includes('WHERE account_id=$1'));
  assert.ok(ledgerHandler.includes('LIMIT 100'));
});

test('GM ledger is server-owned, idempotent, and keeps All Rank free of stakes', async () => {
  const source = await readFile(new URL('src/gm-ledger.mjs', root), 'utf8');
  assert.ok(source.includes('REGULAR_LEAGUE_ENTRY_FEE_GM = 25_000_000'));
  assert.ok(source.includes('MATCH_ENTRY_FEE_GM = 10_000_000'));
  assert.ok(!source.includes('ALL_RANK_STAKES_GM'));
  const server = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(server.includes('all_rank_points_only'));
  assert.ok(server.includes("if(!scheduledFixture.rowCount && mode === 'league')"));
  assert.ok(!source.includes('ALL_RANK_SEASON_FEE_GM'));
  assert.ok(source.includes('FOR UPDATE'));
  assert.ok(source.includes('UNIQUE(account_id, idempotency_key)') || source.includes('idempotency_key'));
  assert.ok(source.includes('insufficient_gm'));
  assert.ok(source.includes("entryType: 'debit'"));
  const migration = await readFile(new URL('migrations/036_gm_accounts_ledger.sql', root), 'utf8');
  assert.ok(migration.includes("currency TEXT NOT NULL DEFAULT 'GM'"));
  assert.ok(migration.includes('CREATE TABLE IF NOT EXISTS gm_ledger'));
});

test('migration runner applies VIP schema before the separately numbered GM ledger schema', async () => {
  const source = await readFile(new URL('src/migrate.js', root), 'utf8');
  assert.ok(source.indexOf("'035_vip_tier_schema.sql'") < source.indexOf("'036_gm_accounts_ledger.sql'"));
});


test('manual Wallet top-up admin approval is approver protected, locked, audited, and credits once', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("req.url.startsWith('/v1/admin/wallet/topups')"));
  const start = source.indexOf('async function reviewManualWalletTopup');
  const end = source.indexOf('async function adminAccounts', start);
  const handler = source.slice(start, end);
  assert.ok(handler.includes("requireAdmin(req, res, 'approver')"));
  assert.ok(handler.includes('FOR UPDATE'));
  assert.ok(handler.includes('UPDATE wallet_accounts SET balance=balance+$2'));
  assert.ok(handler.includes("VALUES($1,$2,'credit',$3,'IDR','Top-up manual diverifikasi admin')"));
  assert.ok(handler.includes('wallet.topup.approved'));
  assert.ok(handler.includes('self_approval_not_allowed'));
  assert.ok(handler.includes("SET status='failed'"));
});
test('manual Wallet top-up migration allows manual provider and unique references', async () => {
  const sql = await readFile(new URL('migrations/045_manual_wallet_topups.sql', root), 'utf8');
  assert.ok(sql.includes("provider IN ('midtrans','manual')"));
  assert.ok(sql.includes('manual_payment_reference'));
  assert.ok(sql.includes('wallet_topups_manual_reference_unique'));
  assert.ok(sql.includes('reviewed_by'));
});

test('logout-all requires an authenticated account and revokes only that account sessions', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  assert.ok(source.includes("req.url === '/v1/auth/logout-all'"));
  const start = source.indexOf('async function logoutAll');
  const end = source.indexOf('async function onlineCanonicalRoster', start);
  const handler = source.slice(start, end);
  assert.ok(handler.includes('authenticatedAccount(req)'));
  assert.ok(handler.includes("UPDATE sessions SET revoked_at=now() WHERE account_id=$1 AND revoked_at IS NULL"));
  assert.ok(!handler.includes('refresh_hash=ANY'));
});


test('both online match modes settle from deterministic server simulations, never client-authored reports', async () => {
  const source = await readFile(new URL('src/server.js', root), 'utf8');
  const start = source.indexOf('async function onlineMatchResult');
  const end = source.indexOf('async function allRankLeaderboard', start);
  assert.ok(start >= 0 && end > start, 'onlineMatchResult handler must exist');
  const handler = source.slice(start, end);
  const liveStart = handler.indexOf('if (m.live)');
  const nonLiveStart = handler.indexOf('} else {', liveStart);
  const settlement = handler.indexOf('const fixtureQ=', nonLiveStart);
  assert.ok(liveStart >= 0 && nonLiveStart > liveStart && settlement > nonLiveStart);
  const livePath = handler.slice(liveStart, nonLiveStart);
  const nonLivePath = handler.slice(nonLiveStart, settlement);
  assert.ok(livePath.includes('SELECT id,minute,side,kind,payload FROM online_live_events WHERE match_id=$1 ORDER BY id'));
  assert.ok(livePath.includes('simulateOnlineLiveMatch(m, liveEventRows)'));
  assert.ok(livePath.includes('normalizeMatchReport(m, { goals: liveSimulation.goals, cards: [], saves: [] })'));
  assert.ok(!livePath.includes('normalizeMatchReport(m, input)'), 'Live score must not be accepted from the client report');
  assert.ok(livePath.includes('createOnlineMatchAttestation'));
  assert.ok(nonLivePath.includes('simulateOnlineMatch(m)'), 'Non-Live MatchEngine must be replayed from the stored server snapshot');
  assert.ok(nonLivePath.includes('normalizeMatchReport(m, { goals: liveSimulation.goals, cards: [], saves: [] })'));
  assert.ok(!nonLivePath.includes('normalizeMatchReport(m, input)'), 'Non-Live score must not be accepted from the client report');
  assert.ok(!nonLivePath.includes('sameReport(home, away)'), 'Two matching client reports are not server authority');
  assert.ok(handler.includes('INSERT INTO online_match_results'));
  assert.ok(handler.includes('verifyOnlineMatchAttestation'), 'completed retries must return only a verified saved receipt');
  assert.ok(source.includes('ONLINE_RESULT_HMAC_KEYRING'));
  assert.ok(handler.includes('onlineResultHmacKeyring.get(row.signature_key_id)'), 'retry verification must use the key ID stored with the historical receipt');
  assert.ok(handler.includes('signingKeyId: onlineMatchSigningKeyId'), 'new receipts must record the active key ID');
  assert.ok(!source.includes('KeeyX.online-match-result.key.v1|'), 'result signing key must be independent from OTP secret rotation');

  const client = await readFile(new URL('../app/src/main/java/com/keey/x/NativeOnlineApiClient.java', root), 'utf8');
  assert.ok(client.includes('reportServerResult(String token, String matchId)'));
  assert.ok(client.includes('reportLive(String token, String matchId)'));
  const liveUi = await readFile(new URL('../app/src/main/java/com/keey/x/LiveOnlineMatch.java', root), 'utf8');
  assert.ok(liveUi.includes('api.reportLive(token, match.id)'));
  assert.ok(!liveUi.includes('api.report(token, match.id, goals)'), 'Live UI must not submit a client-generated goals array');
  const screens = await readFile(new URL('../app/src/main/java/com/keey/x/GameScreens.java', root), 'utf8');
  assert.ok(screens.includes('api.reportServerResult(token,match.id)'), 'All Rank must request a server result');
  assert.ok(screens.includes('api.reportServerResult(token, match.id)'), 'Online League must request a server result');
  assert.ok(!screens.includes('api.report(token,match.id,goals)'));
  assert.ok(screens.includes('applyServerResultReceipt(outcome,receipt)'));

  const migration = await readFile(new URL('migrations/056_online_match_server_results.sql', root), 'utf8');
  assert.ok(migration.includes('CREATE TABLE IF NOT EXISTS online_match_results'));
  const runner = await readFile(new URL('src/migrate.js', root), 'utf8');
  assert.ok(runner.includes('"056_online_match_server_results.sql"'));
});
