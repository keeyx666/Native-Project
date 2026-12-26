import http from 'node:http';
import { randomBytes, randomUUID, createHash, createHmac, timingSafeEqual, createSign, createCipheriv, createDecipheriv, createPublicKey, generateKeyPairSync } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { gunzipSync, gzipSync } from 'node:zlib';
import { OAuth2Client, GoogleAuth } from 'google-auth-library';
import nodemailer from 'nodemailer';
import pg from 'pg';
import { collectStorageReport } from '../ops/storage-report.mjs';
import { readBackupStatusStore } from '../ops/backup-status-store.mjs';
import { readBackupAlertQueue } from '../ops/backup-alerts.mjs';
import { startPromoSync, promoFromRows } from './promo-sync.mjs';
import { evaluateCompetitiveSave } from './competitive-save-policy.mjs';
import { inspectCloudSave, validCloudSaveSlot, cloudSaveRevisionPage } from './cloud-career-saves.mjs';
import { signXsaveEnvelope, canonicalJson } from './xsave-signature.mjs';
import { normalizeMasterLeagueRosterForOnline, buildCanonicalOnlineMatchTeam } from './online-league-roster.mjs';
import { buildOfficialOnlineSquad } from './online-official-squad.mjs';
import { ageRosterForNextSeason } from './online-player-aging.mjs';
import { REGULAR_LEAGUE_ENTRY_FEE_GM, LEAGUE_PRIZE_GM, MATCH_ENTRY_FEE_GM, MATCH_WIN_REWARD_GM, MATCH_DRAW_REWARD_GM, matchRewardsForScore, debitGm, creditGm } from './gm-ledger.mjs';
import { simulateScheduledFixture } from './online-league-simulation.mjs';
import { makeLeagueCode, buildRoundRobinFixtures, classifyLeagueMovement, nextDivisionForMovement, seasonRewardPoints, scheduleLeagueRound, initialDivisionForNewEntrant, LEAGUE_KICKOFF_HOURS_WIB } from './online-league-management.mjs';
import { sanitizeTeam, newNonce, normalizeGoals, normalizeMatchReport, sameReport, statRows, RANK_SORTS, liveMinute, validateLiveAction, LIVE_DELAY_MINUTES } from './online-match.mjs';
import { createOnlineMatchAttestation, simulateOnlineLiveMatch, verifyOnlineMatchAttestation } from './online-live-engine.mjs';
import { simulateOnlineMatch } from './online-match-engine.mjs';
import { loadOnlineResultHmacKeyring } from './online-result-keyring.mjs';
import { normalizeChatRoom, normalizeChatBody, normalizeChatReport, isChatAccountId, reviewChatReport } from './global-chat.mjs';
import { restrictions, appeal, pendingAppeals, decideAppeal } from './chat-appeals.mjs';
import { syncLanguage } from './account-language.mjs';
const env = process.env;
const liveSecPerMin = Math.max(0.5, Math.min(5, Number(env.LIVE_SECONDS_PER_MINUTE) || 1.5)), liveCountdownSec = 10;

const { Pool } = pg;
const required = ['DATABASE_URL'];
const missing = required.filter(k => !env[k]);
if (missing.length) { console.error(`Missing required environment: ${missing.join(', ')}`); process.exit(1); }
const otpHmacSecret = env.OTP_HMAC_SECRET || randomBytes(32);
const {
  keys: onlineResultHmacKeyring,
  activeKeyId: onlineMatchSigningKeyId,
  activeKey: onlineMatchSigningKey
} = loadOnlineResultHmacKeyring({
  keyringJson: env.ONLINE_RESULT_HMAC_KEYRING,
  activeKeyId: env.ONLINE_RESULT_HMAC_ACTIVE_KEY_ID
});
if (Buffer.from(otpHmacSecret).length < 32) throw new Error('OTP_HMAC_SECRET must be at least 32 bytes');
if (env.PAYMENT_WEBHOOK_SECRET && Buffer.from(env.PAYMENT_WEBHOOK_SECRET).length < 32) throw new Error('PAYMENT_WEBHOOK_SECRET must be at least 32 bytes');
const pool = new Pool({
  connectionString: env.DATABASE_URL,
  ssl: env.PGSSLMODE === 'disable' ? false : { rejectUnauthorized: true },
  // Limits are per API process. Keep defaults conservative until staging measurements justify a change.
  max: clampInt(env.PG_POOL_MAX, 10, 1, 50),
  idleTimeoutMillis: clampInt(env.PG_IDLE_TIMEOUT_MS, 30000, 5000, 120000),
  connectionTimeoutMillis: clampInt(env.PG_CONNECTION_TIMEOUT_MS, 5000, 1000, 30000)
});
pool.on('error', (error) => {
  console.error('postgres_idle_client_error', { name: error?.name || 'Error' });
});
const google = env.GOOGLE_WEB_CLIENT_ID ? new OAuth2Client(env.GOOGLE_WEB_CLIENT_ID) : null;
const firebaseAuth = env.FIREBASE_PROJECT_ID && env.GOOGLE_APPLICATION_CREDENTIALS ? new GoogleAuth({ scopes: ['https://www.googleapis.com/auth/firebase.messaging'] }) : null;
let firebaseClientPromise = null;
const smtpConfigured = ['SMTP_HOST','SMTP_USER','SMTP_PASS','SMTP_FROM'].every(key => !!env[key]);
const mailer = smtpConfigured ? nodemailer.createTransport({ host: env.SMTP_HOST, port: Number(env.SMTP_PORT || 587), secure: env.SMTP_SECURE === 'true', auth: { user: env.SMTP_USER, pass: env.SMTP_PASS } }) : null;
const emailConfigured = Boolean(env.RESEND_API_KEY || mailer);
const emailFrom = env.RESEND_FROM || env.SMTP_FROM || 'onboarding@resend.dev';
let vipPrivateKey = env.VIP_RSA_PRIVATE_KEY || (env.VIP_RSA_PRIVATE_KEY_PATH ? await readFile(env.VIP_RSA_PRIVATE_KEY_PATH, 'utf8') : null);
let vipPublicKeyBase64 = vipPrivateKey
  ? createPublicKey(vipPrivateKey).export({ type: 'spki', format: 'der' }).toString('base64')
  : null;

if (!vipPrivateKey && env.VIP_RSA_KEY_ENCRYPTION_KEY) {
  const encryptionKeyHex = env.VIP_RSA_KEY_ENCRYPTION_KEY.trim();
  const encryptionKey = Buffer.from(encryptionKeyHex, 'hex');
  if (!/^[0-9a-f]{64}$/i.test(encryptionKeyHex) || encryptionKey.length !== 32)
    throw new Error('VIP_RSA_KEY_ENCRYPTION_KEY must be 64 hex characters');

  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    await client.query('SELECT pg_advisory_xact_lock($1,$2)', [74111, 1]);
    let stored = await client.query(
      'SELECT private_key_ciphertext,private_key_iv,private_key_auth_tag,public_key_spki_base64 FROM keeyx_vip_signing_keys WHERE key_id=1 FOR UPDATE'
    );
    if (!stored.rowCount) {
      const pair = generateKeyPairSync('rsa', {
        modulusLength: 3072,
        publicKeyEncoding: { type: 'spki', format: 'der' },
        privateKeyEncoding: { type: 'pkcs8', format: 'pem' }
      });
      const iv = randomBytes(12);
      const cipher = createCipheriv('aes-256-gcm', encryptionKey, iv);
      const encrypted = Buffer.concat([cipher.update(pair.privateKey, 'utf8'), cipher.final()]);
      await client.query(
        `INSERT INTO keeyx_vip_signing_keys
          (key_id,algorithm,private_key_ciphertext,private_key_iv,private_key_auth_tag,public_key_spki_base64)
         VALUES(1,'RSA-SHA256',$1,$2,$3,$4)`,
        [encrypted, iv, cipher.getAuthTag(), pair.publicKey.toString('base64')]
      );
      stored = await client.query(
        'SELECT private_key_ciphertext,private_key_iv,private_key_auth_tag,public_key_spki_base64 FROM keeyx_vip_signing_keys WHERE key_id=1'
      );
    }
    const row = stored.rows[0];
    const decipher = createDecipheriv('aes-256-gcm', encryptionKey, row.private_key_iv);
    decipher.setAuthTag(row.private_key_auth_tag);
    vipPrivateKey = Buffer.concat([
      decipher.update(row.private_key_ciphertext),
      decipher.final()
    ]).toString('utf8');
    vipPublicKeyBase64 = row.public_key_spki_base64;
    await client.query('COMMIT');
    console.log('VIP RSA signing key loaded from encrypted persistent storage');
  } catch (error) {
    await client.query('ROLLBACK').catch(() => {});
    throw error;
  } finally {
    client.release();
  }
}
const xsaveSigningPrivateKey = env.XSAVE_ED25519_PRIVATE_KEY_PATH
  ? await readFile(env.XSAVE_ED25519_PRIVATE_KEY_PATH, 'utf8') : null;
const xsaveSigningKeyId = env.XSAVE_ED25519_KEY_ID || 'keeyx-ed25519-v1';
const xsaveSigningPublicKeys = xsaveSigningPrivateKey
  ? { [xsaveSigningKeyId]: createPublicKey(xsaveSigningPrivateKey) } : {};
const accessTtl = clampInt(env.ACCESS_TOKEN_TTL_SECONDS, 900, 300, 3600);
const refreshDays = clampInt(env.REFRESH_TOKEN_TTL_DAYS, 30, 1, 90);
const otpTtl = clampInt(env.OTP_TTL_SECONDS, 300, 120, 600);
const otpMax = clampInt(env.OTP_MAX_ATTEMPTS, 5, 3, 8);
const server = http.createServer((req, res) => void route(req, res));
server.headersTimeout = 10000; server.requestTimeout = 180000; server.maxRequestsPerSocket = 100;
server.listen(Number(env.PORT || 8080), '0.0.0.0', () => console.log(`KeeyX API listening on ${env.PORT || 8080}`));

async function route(req, res) {
  setHeaders(res);
  if (req.method === 'OPTIONS') { res.writeHead(204).end(); return; }
  if (req.method === 'GET' && ['/admin','/admin/','/admin/admin.css','/admin/admin.js'].includes(req.url)) {
    const asset = req.url.endsWith('.css') ? ['../admin/admin.css','text/css; charset=utf-8'] : req.url.endsWith('.js') ? ['../admin/admin.js','text/javascript; charset=utf-8'] : ['../admin/index.html','text/html; charset=utf-8'];
    try {
      const content = await readFile(new URL(asset[0], import.meta.url));
      res.setHeader('Content-Type', asset[1]);
      res.setHeader('Cache-Control', 'no-store');
      res.setHeader('Content-Security-Policy', "default-src 'self'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self' data:; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
      res.setHeader('X-Frame-Options','DENY');
      res.writeHead(200).end(content); return;
    } catch { send(res, 404, { error: 'not_found' }); return; }
  }
  if (req.method === 'GET' && req.url === '/healthz') { try { await pool.query('SELECT 1'); send(res, 200, { status: 'ok', database: 'ok' }); } catch { send(res, 503, { status: 'unavailable', database: 'unavailable' }); } return; }
  if (req.method === 'GET' && req.url === '/v1/meta/vip-public-key') {
    if (!vipPublicKeyBase64) return send(res, 503, { error: 'vip_signing_not_configured' });
    return send(res, 200, { algorithm: 'RSA-SHA256', format: 'X.509 SPKI DER Base64', public_key_base64: vipPublicKeyBase64 });
  }
  if (req.method === 'GET' && req.url === '/v1/meta/capabilities') {
    return send(res, 200, {
      google_login: Boolean(google),
      email_otp: Boolean(emailConfigured && env.OTP_HMAC_SECRET),
      vip_signing: Boolean(vipPrivateKey && vipPublicKeyBase64),
      midtrans_checkout: midtransConfigured(),
      midtrans_environment: midtransConfigured() ? (env.MIDTRANS_ENV || 'sandbox') : null,
      paypal_checkout: paypalConfigured(),
      push_notifications: Boolean(firebaseAuth && env.FIREBASE_PROJECT_ID),
      admin_allowlist: Boolean((env.ADMIN_EMAILS || '').trim()),
      admin_mfa_encryption: Boolean(env.ADMIN_MFA_ENCRYPTION_KEY)
    });
  }
    if (req.method === 'POST' && req.url === '/v1/admin/mfa/setup') return await adminMfaSetup(req, res);
  if (req.method === 'POST' && req.url === '/v1/admin/mfa/confirm') return await adminMfaConfirm(req, res);
  if (req.method === 'GET' && req.url === '/v1/admin/overview') return await adminOverview(req, res);
  if (req.method === 'GET' && (req.url === '/v1/admin/chat/reports' || req.url.startsWith('/v1/admin/chat/reports?'))) return await adminChatReports(req,res);
  if (req.url === '/v1/admin/chat/appeals' && req.method === 'GET') {
    const admin = await requireAdmin(req,res,'operator');
    if (!admin) return;
    const appeals = await pendingAppeals(pool,admin.id);
    await auditAdmin(admin.id,'chat.appeals.viewed','chat_restrictions',null,{count:appeals.length});
    return send(res,200,{appeals});
  }
  if (req.url === '/v1/admin/chat/appeals/review' && req.method === 'POST') {
    const admin = await requireAdmin(req,res,'operator');
    if (!admin) return;
    const code = await decideAppeal(pool,auditAdmin,admin.id,await body(req));
    return send(res,code,code===200 ? {reviewed:true} : {error:code===400?'invalid_review':'review_unavailable'});
  }
  const adminChatReviewParts = req.method === 'POST' ? req.url.split('/') : [];
  const adminChatReviewId = Number(adminChatReviewParts[5]);
  if (adminChatReviewParts.length === 7
      && adminChatReviewParts[1] === 'v1'
      && adminChatReviewParts[2] === 'admin'
      && adminChatReviewParts[3] === 'chat'
      && adminChatReviewParts[4] === 'reports'
      && /^[0-9]+$/.test(adminChatReviewParts[5] || '')
      && Number.isSafeInteger(adminChatReviewId) && adminChatReviewId > 0
      && adminChatReviewParts[6] === 'review')
    return await reviewAdminChatReport(req,res,adminChatReviewId);
  if (req.method === 'GET' && req.url.startsWith('/v1/admin/wallet/topups')) return await adminWalletTopups(req, res);
  const manualWalletReviewMatch = req.method === 'POST' && req.url.match(/^\/v1\/admin\/wallet\/topups\/([0-9a-f-]{36})\/(approve|reject)$/i);
  if (manualWalletReviewMatch) return await reviewManualWalletTopup(req,res,manualWalletReviewMatch[1],manualWalletReviewMatch[2].toLowerCase());
  if (req.method === 'GET' && req.url === '/v1/admin/backup/storage') return await adminBackupStorage(req, res);
  if (req.method === 'GET' && req.url === '/v1/admin/backup/status') return await adminBackupStatus(req, res);
  if (req.method === 'GET' && req.url === '/v1/admin/backup/alerts') return await adminBackupAlerts(req, res);
  if (req.method === 'GET' && req.url.startsWith('/v1/admin/security/events')) return await adminSecurityEvents(req, res);
  if (req.method === 'GET' && req.url === '/v1/admin/security/alerts') return await adminSecurityAlerts(req,res);
  if (req.method === 'PUT' && req.url === '/v1/admin/security/alerts/config') return await updateAdminSecurityAlertConfig(req,res);
  if (req.method === 'GET' && req.url === '/v1/admin/security/incidents') return await adminSecurityIncidents(req,res);
  const incidentMatch = req.method === 'POST' && req.url.match(/^\/v1\/admin\/security\/incidents\/(\d+)\/(acknowledge|resolve)$/);
  if (incidentMatch) return await updateAdminSecurityIncident(req,res,Number(incidentMatch[1]),incidentMatch[2]);
  if (req.method === 'GET' && req.url === '/v1/admin/staff') return await adminStaffList(req, res);
  if (req.method === 'PUT' && req.url === '/v1/admin/staff') return await adminStaffUpdate(req, res);
    if (req.method === 'GET' && req.url === '/v1/admin/orders') return await adminOrders(req, res);
    if (req.method === 'GET' && req.url.startsWith('/v1/admin/accounts')) return await adminAccounts(req, res);
    if (req.method === 'GET' && req.url === '/v1/admin/catalog') return await adminCatalog(req, res);
    if (req.method === 'PUT' && req.url === '/v1/admin/catalog') return await updateAdminCatalog(req, res);
    if (req.method === 'GET' && req.url === '/v1/admin/promotions') return await adminPromotions(req, res);
    if (req.method === 'GET' && req.url.startsWith('/v1/admin/audit')) return await adminAuditLog(req, res);
    if (req.method === 'GET' && req.url === '/v1/admin/approvals') return await adminApprovals(req, res);
    const approveMatch = req.method === 'POST' && req.url.match(/^\/v1\/admin\/approvals\/([0-9a-f-]{36})\/approve$/i);
    if (approveMatch) return await approveAdminAction(req, res, approveMatch[1]);
    if (req.method === 'POST' && req.url === '/v1/admin/promotions') return await saveAdminPromotion(req, res);
    const adminVipMatch = req.method === 'POST' && req.url.match(/^\/v1\/admin\/accounts\/([0-9a-f-]{36})\/vip$/i);
    if (adminVipMatch) return await adminSetVip(req, res, adminVipMatch[1]);
  try {
    if (req.method === 'POST' && req.url === '/v1/payments/midtrans/webhook') return await midtransWebhook(req, res);
    if (req.method === 'GET' && req.url === '/v1/gm') return await getGmAccount(req, res);
    if (req.method === 'GET' && req.url === '/v1/gm/ledger') return await listGmLedger(req, res);
    if (req.method === 'GET' && req.url === '/v1/wallet/topup-instructions') return await getManualTopupInstructions(req, res);
    if (req.method === 'POST' && req.url === '/v1/wallet/topups') return await createWalletTopup(req, res);
    if (req.method === 'GET' && req.url === '/v1/wallet') return await getWallet(req, res);
    if (req.method === 'GET' && req.url === '/v1/wallet/transactions') return await listWalletTransactions(req, res);
    if (req.method === 'POST' && req.url === '/v1/wallet/vip-purchases') return await createWalletVipPurchase(req, res);
    const walletStatusMatch = req.method === 'GET' && req.url.match(/^\/v1\/wallet\/topups\/([A-Za-z0-9-]{1,64})\/status$/);
    if (walletStatusMatch) return await getWalletTopupStatus(req, res, walletStatusMatch[1]);
    if (req.method === 'POST' && req.url === '/v1/payments/webhook') return await paymentWebhook(req, res);
    if (req.method === 'POST' && req.url === '/v1/payments/paypal/webhook') return await paypalWebhook(req, res);
    if (req.method === 'POST' && req.url === '/v1/payments/paypal/capture') return await capturePaypalOrder(req, res);
    if (req.method === 'GET' && req.url === '/v1/payments/catalog') return send(res, 200, { currency: 'IDR', plans: await paymentPlans() });
    if (req.method === 'GET' && req.url === '/v1/promo') { const q = await pool.query(`SELECT discount_percent,starts_at,ends_at FROM vip_promotions WHERE enabled=true AND ends_at>now()`); return send(res, 200, promoFromRows(q.rows)); }
    if (req.method === 'POST' && req.url === '/v1/payments/orders') return await createPaymentOrder(req, res);
    if (req.method === 'GET' && req.url === '/v1/payments/orders') return await listPaymentOrders(req, res);
    const paymentStatusMatch = req.method === 'GET' && req.url.match(/^\/v1\/payments\/orders\/([A-Za-z0-9-]{1,64})\/status$/);
    if (paymentStatusMatch) return await getPaymentOrderStatus(req, res, paymentStatusMatch[1]);
    if (req.method === 'POST' && req.url === '/v1/account/language') {
      const account = await authenticatedAccount(req);
      if (!account) return send(res, 401, {error:'unauthorized'});
      const language = await syncLanguage(pool, account.id, await body(req));
      return language ? send(res, 200, {language}) : send(res, 400, {error:'invalid_language'});
    }
    if (req.method === 'POST' && req.url === '/v1/auth/session') return await googleSession(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/email/otp/request') return await otpRequest(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/email/otp/verify') return await otpVerify(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/refresh') return await refresh(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/logout-all') return await logoutAll(req, res);
    if (req.method === 'POST' && req.url === '/v1/auth/logout') return await logout(req, res);
    if (req.method === 'GET' && req.url === '/v1/me/entitlement') return await entitlement(req, res);
    if (req.method === 'POST' && req.url === '/v1/xsave/sign') return await signCareerXsave(req, res);
    if (req.method === 'GET' && req.url === '/v1/cloud/saves') return await listCloudCareerSaves(req, res);
    if (req.method === 'GET' && req.url === '/v1/cloud/usage') return await getCloudCareerSaveUsage(req, res);
    const cloudRevisionDownloadMatch = req.url.match(/^\/v1\/cloud\/saves\/([a-zA-Z0-9_-]{1,48})\/revisions\/([1-9][0-9]{0,14})$/);
    if (cloudRevisionDownloadMatch && req.method === 'GET')
      return await getCloudCareerSaveRevision(req, res, cloudRevisionDownloadMatch[1], cloudRevisionDownloadMatch[2]);
    const cloudHistoryMatch = req.url.match(/^\/v1\/cloud\/saves\/([a-zA-Z0-9_-]{1,48})\/revisions(?:\?before_revision=([1-9][0-9]{0,14}))?$/);
    if (cloudHistoryMatch && req.method === 'GET')
      return await listCloudCareerSaveRevisions(req, res, cloudHistoryMatch[1], cloudHistoryMatch[2] || null);
    const cloudSaveMatch = req.url.match(/^\/v1\/cloud\/saves\/([a-zA-Z0-9_-]{1,48})$/);
    if (cloudSaveMatch && req.method === 'PUT') return await putCloudCareerSave(req, res, cloudSaveMatch[1]);
    if (cloudSaveMatch && req.method === 'GET') return await getCloudCareerSave(req, res, cloudSaveMatch[1]);
    if (req.method === 'POST' && req.url === '/v1/competitive/save/validate') return await validateCompetitiveSave(req, res);
    if (req.method === 'POST' && req.url === '/v1/notifications/push/register') return await registerPushDevice(req,res);
    if (req.method === 'DELETE' && req.url === '/v1/notifications/push/register') return await unregisterPushDevice(req,res);
    if (req.method === 'GET' && (req.url === '/v1/chat/messages' || req.url.startsWith('/v1/chat/messages?'))) return await chatMessages(req,res);
    if (req.method === 'POST' && req.url === '/v1/chat/messages') return await chatSend(req,res);
    if (req.method === 'GET' && req.url === '/v1/chat/restrictions') {
      const account = await authenticatedAccount(req);
      if (!account) return send(res,401,{error:'unauthorized'});
      return send(res,200,{restrictions:await restrictions(pool,account.id)});
    }
    if (req.method === 'POST' && req.url === '/v1/chat/appeals') {
      const account = await authenticatedAccount(req);
      if (!account) return send(res,401,{error:'unauthorized'});
      const code = await appeal(pool,account.id,await body(req));
      return send(res,code,code===201 ? {submitted:true} : {error:code===400?'invalid_appeal':'appeal_unavailable'});
    }
    if (req.method === 'POST' && req.url === '/v1/chat/reports') return await chatReport(req,res);
    if (req.method === 'POST' && req.url === '/v1/chat/blocks') return await chatBlock(req,res);
    if (req.method === 'GET' && req.url === '/v1/online/catalog/clubs') return await onlineCatalogClubs(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/catalog/players')) return await onlineCatalogPlayers(req,res);
    if (req.method === 'GET' && req.url === '/v1/online/all-rank/profile') return await getAllRankProfile(req,res);
    if (req.method === 'POST' && req.url === '/v1/online/all-rank/profile') return await saveAllRankProfile(req,res);
    if (req.method === 'POST' && req.url === '/v1/online/leagues/register') return await registerSystemLeague(req, res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/fixtures?')) return await onlineLeagueFixtures(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/standings?')) return await onlineLeagueStandings(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/roster?')) return await myOnlineLeagueRoster(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/movements?')) return await onlineLeagueMovements(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/stats')) return await onlineLeagueStats(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/transfers?')) return await onlineLeagueTransfers(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/transfers/offers?')) return await onlineTransferOffers(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/transfers/budget?')) return await onlineTransferBudget(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/contracts?')) return await onlineLeagueContracts(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/leagues/contracts/alerts?')) return await onlineLeagueContractAlerts(req,res);
    if (req.method === 'POST' && ['/v1/online/leagues/contracts/sign','/v1/online/leagues/contracts/renew'].includes(req.url)) return await signOnlinePlayerContract(req,res);
    if (req.method === 'POST' && req.url === '/v1/online/leagues/transfers/propose') return await proposeOnlineTransfer(req,res);
    if (req.method === 'POST' && req.url === '/v1/online/leagues/transfers/resolve') return await resolveOnlineTransfer(req,res);
    if (req.method === 'POST' && ['/v1/online/leagues','/v1/online/leagues/join'].includes(req.url)) return send(res,410,{error:'player_created_leagues_disabled'});
    if (req.method === 'GET' && req.url === '/v1/online/leagues/mine') return await myOnlineLeagues(req, res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/competitions/qualifications?')) return await myOnlineCompetitionQualifications(req,res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/all-rank')) return await allRankLeaderboard(req,res);
    if (req.method === 'POST' && req.url === '/v1/online/queue') return await onlineQueueJoin(req, res);
    if (req.method === 'GET' && req.url === '/v1/online/queue') return await onlineQueuePoll(req, res);
    if (req.method === 'DELETE' && req.url === '/v1/online/queue') return await onlineQueueLeave(req, res);
    const liveStateMatch = req.method === 'GET' && req.url.match(/^\/v1\/online\/live\/([0-9a-f-]{36})(\?since=\d{1,12})?$/i);
    if (liveStateMatch) return await onlineLiveState(req, res, liveStateMatch[1], Number((liveStateMatch[2] || '').slice(7)) || 0);
    const liveActionMatch = req.method === 'POST' && req.url.match(/^\/v1\/online\/live\/([0-9a-f-]{36})\/action$/i);
    if (liveActionMatch) return await onlineLiveAction(req, res, liveActionMatch[1]);
    const onlineResultMatch = req.method === 'POST' && req.url.match(/^\/v1\/online\/matches\/([0-9a-f-]{36})\/result$/i);
    if (onlineResultMatch) return await onlineMatchResult(req, res, onlineResultMatch[1]);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/rank/seasons')) return await onlineRankSeasons(req, res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/rank/player?')) return await onlinePlayerProfile(req, res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/rank/club?')) return await onlineClubProfile(req, res);
    if (req.method === 'GET' && req.url.startsWith('/v1/online/rank')) return await onlineRank(req, res);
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
  { id: 'vip-365d', days: 365, amount: 1200000 }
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
  return !!(env.MIDTRANS_SERVER_KEY && env.MIDTRANS_CLIENT_KEY && env.MIDTRANS_SIGNATURE_SECRET_KEY && ['sandbox','production'].includes(env.MIDTRANS_ENV || 'sandbox'));
}
function midtransSnapBaseUrl() {
  return env.MIDTRANS_ENV === 'production' ? 'https://app.midtrans.com' : 'https://app.sandbox.midtrans.com';
}
function midtransCoreBaseUrl() {
  return env.MIDTRANS_ENV === 'production' ? 'https://api.midtrans.com' : 'https://api.sandbox.midtrans.com';
}
async function paymentPlans() {
  const q = await pool.query(`SELECT c.plan_id,c.days,c.amount,p.enabled,p.discount_percent,p.starts_at,p.ends_at FROM vip_catalog c LEFT JOIN vip_promotions p ON p.plan_id=c.plan_id AND p.enabled=true AND now() BETWEEN p.starts_at AND p.ends_at ORDER BY c.days`);
  return q.rows.map(r => {
    const storedAmount = Number(r.amount);
    const cappedAmount = r.plan_id === 'vip-365d' ? Math.min(storedAmount, 1200000) : storedAmount;
    return {
      id: r.plan_id,
      days: r.days,
      amount: Math.max(1, Math.round(cappedAmount * (1 - (Number(r.discount_percent || 0) / 100)))),
      currency: 'IDR',
      providers: { midtrans: midtransConfigured() ? { enabled: true, environment: env.MIDTRANS_ENV || 'sandbox' } : { enabled: false } }
    };
  });
}
async function getVipPlan(id) {
  const q = await pool.query(
    `SELECT c.plan_id AS id,c.days,GREATEST(1,round(c.amount*(1-coalesce(p.discount_percent,0)::numeric/100)))::bigint AS amount
     FROM vip_catalog c
     LEFT JOIN vip_promotions p ON p.plan_id=c.plan_id AND p.enabled=true AND now() BETWEEN p.starts_at AND p.ends_at
     WHERE c.plan_id=$1`,
    [id]
  );
  if (!q.rows[0]) return null;
  const row = q.rows[0];
  const storedAmount = Number(row.amount);
  return {
    ...row,
    days: Number(row.days),
    amount: row.id === 'vip-365d' ? Math.min(storedAmount, 1200000) : storedAmount
  };
}
async function createPaymentOrder(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!midtransConfigured()) return send(res, 503, { error: 'midtrans_not_configured', checkout_available: false });
  const b = await body(req); const plan = await getVipPlan(b.plan_id);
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
  const expected = createHash('sha512').update(`${b.order_id}${b.status_code}${b.gross_amount}${env.MIDTRANS_SIGNATURE_SECRET_KEY}`).digest();
  const supplied = Buffer.from(b.signature_key, 'hex');
  if (supplied.length !== expected.length || !timingSafeEqual(supplied, expected)) return send(res, 401, { error: 'invalid_notification_signature' });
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
      const plan = await getVipPlan(order.plan_id); if (!plan) throw new Error('Unknown stored VIP plan');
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


async function getGmAccount(req, res) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  await pool.query(
    'INSERT INTO gm_accounts(account_id,balance) VALUES($1,0) ON CONFLICT(account_id) DO NOTHING',
    [account.id]
  );
  const q = await pool.query(
    'SELECT balance,updated_at FROM gm_accounts WHERE account_id=$1',
    [account.id]
  );
  return send(res, 200, {
    balance: Number(q.rows[0].balance),
    currency: 'GM',
    regular_league_entry_fee: REGULAR_LEAGUE_ENTRY_FEE_GM,
    league_prizes: LEAGUE_PRIZE_GM,
    match_win_reward: MATCH_WIN_REWARD_GM,
    match_draw_reward: MATCH_DRAW_REWARD_GM,
    match_loss_reward: 0,
    updated_at: q.rows[0].updated_at
  });
}

async function listGmLedger(req, res) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query(
    'SELECT id,entry_type,amount,balance_after,reference_type,reference_id,description,created_at FROM gm_ledger WHERE account_id=$1 ORDER BY created_at DESC,id DESC LIMIT 100',
    [account.id]
  );
  return send(res, 200, {
    transactions: q.rows.map(x => ({
      ...x, amount: Number(x.amount), balance_after: Number(x.balance_after)
    })),
    currency: 'GM'
  });
}

function manualTopupConfigured() {
  return isString((env.TOPUP_BANK_NAME || '').trim(),80)
    && isString((env.TOPUP_BANK_ACCOUNT_NAME || '').trim(),100)
    && isString((env.TOPUP_BANK_ACCOUNT_NUMBER || '').trim(),40);
}
function manualTopupInstructions() {
  if (!manualTopupConfigured()) return null;
  return {method:'manual_bank_transfer',bank_name:env.TOPUP_BANK_NAME.trim(),
    account_name:env.TOPUP_BANK_ACCOUNT_NAME.trim(),account_number:env.TOPUP_BANK_ACCOUNT_NUMBER.trim(),
    instructions:isString((env.TOPUP_TRANSFER_INSTRUCTIONS || '').trim(),500)
      ? env.TOPUP_TRANSFER_INSTRUCTIONS.trim()
      : 'Transfer sesuai nominal. Saldo baru ditambahkan setelah admin memeriksa pembayaran.'};
}
async function getManualTopupInstructions(req,res) {
  const account=await authenticatedAccount(req);
  if(!account)return send(res,401,{error:'unauthorized'});
  const instructions=manualTopupInstructions();
  if(!instructions)return send(res,503,{error:'manual_topup_not_configured'});
  send(res,200,{currency:'IDR',min_amount:10000,max_amount:5000000,instructions});
}
async function createWalletTopup(req,res) {
  const account=await authenticatedAccount(req);
  if(!account)return send(res,401,{error:'unauthorized'});
  if(!manualTopupConfigured())return send(res,503,{error:'manual_topup_not_configured'});
  const b=await body(req),amount=Number(b.amount);
  const payerName=typeof b.payer_name==='string'?b.payer_name.trim():'';
  const paymentReference=typeof b.payment_reference==='string'?b.payment_reference.trim():'';
  const note=typeof b.note==='string'?b.note.trim():'';
  if (!Number.isSafeInteger(amount) || amount < 10000 || amount > 5000000) return send(res,400,{error:'invalid_amount',min:10000,max:5000000,currency:'IDR'});
  if(payerName.length<2||payerName.length>80||/[\r\n]/.test(payerName))return send(res,400,{error:'invalid_payer_name'});
  if(paymentReference.length<3||paymentReference.length>100||/[\r\n]/.test(paymentReference))return send(res,400,{error:'invalid_payment_reference'});
  if(note.length>300||/[\r\n]/.test(note))return send(res,400,{error:'invalid_note'});
  const pending=await pool.query(
    `SELECT count(*)::int AS count FROM wallet_topups WHERE account_id=$1 AND provider='manual'
      AND status='pending' AND created_at>now()-interval '24 hours'`,[account.id]);
  if(pending.rows[0].count>=3)return send(res,429,{error:'too_many_pending_topups'});
  try {
    const inserted=await pool.query(
      `INSERT INTO wallet_topups(account_id,amount,currency,status,provider,manual_payer_name,manual_payment_reference,manual_note)
       VALUES($1,$2,'IDR','pending','manual',$3,$4,$5)
       RETURNING id,amount,currency,status,provider,manual_payment_reference,created_at`,
      [account.id,amount,payerName,paymentReference,note||null]);
    return send(res,201,{topup:publicTopup(inserted.rows[0]),instructions:manualTopupInstructions(),
      message:'Permintaan top-up dikirim dan menunggu verifikasi admin.'});
  } catch(error) {
    if(error?.code==='23505')return send(res,409,{error:'duplicate_payment_reference'});
    throw error;
  }
}
async function createWalletVipPurchase(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const key = req.headers['idempotency-key'];
  if (typeof key !== 'string' || !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(key)) return send(res, 400, { error: 'idempotency_key_required' });
  const b = await body(req); const plan = await getVipPlan(b.plan_id);
  if (!plan) return send(res, 400, { error: 'invalid_plan' });
  const c = await pool.connect();
  try {
    await c.query('BEGIN');
    await c.query(`INSERT INTO wallet_vip_purchases(account_id,idempotency_key,plan_id,amount,currency,status) VALUES($1,$2,$3,$4,'IDR','pending') ON CONFLICT(account_id,idempotency_key) DO NOTHING`, [account.id, key, plan.id, plan.amount]);
    const selected = await c.query('SELECT * FROM wallet_vip_purchases WHERE account_id=$1 AND idempotency_key=$2 FOR UPDATE', [account.id, key]);
    const purchase = selected.rows[0];
    if (!purchase || purchase.plan_id !== plan.id || Number(purchase.amount) !== plan.amount) { await c.query('ROLLBACK'); return send(res, 409, { error: 'idempotency_key_conflict' }); }
    if (purchase.status === 'paid') {
      const wallet = await c.query('SELECT balance FROM wallet_accounts WHERE account_id=$1', [account.id]);
      await c.query('COMMIT');
      return send(res, 200, { purchase: publicWalletVipPurchase(purchase), balance: Number(wallet.rows[0]?.balance || 0), currency: 'IDR', replayed: true });
    }
    if (purchase.status !== 'pending') { await c.query('COMMIT'); return send(res, 409, { error: 'purchase_not_pending' }); }
    await c.query(`INSERT INTO wallet_accounts(account_id,balance) VALUES($1,0) ON CONFLICT(account_id) DO NOTHING`, [account.id]);
    const wallet = await c.query('SELECT balance FROM wallet_accounts WHERE account_id=$1 FOR UPDATE', [account.id]);
    if (Number(wallet.rows[0].balance) < plan.amount) {
      await c.query(`UPDATE wallet_vip_purchases SET status='failed' WHERE id=$1 AND status='pending'`, [purchase.id]);
      await c.query('COMMIT');
      return send(res, 409, { error: 'insufficient_balance', required: plan.amount, balance: Number(wallet.rows[0].balance), currency: 'IDR' });
    }
    const accountRow = await c.query('SELECT vip_expires_at FROM accounts WHERE id=$1 FOR UPDATE', [account.id]);
    if (!accountRow.rows[0]) throw new Error('Account not found');
    const expiry = Math.max(epoch(), Number(accountRow.rows[0].vip_expires_at || 0)) + plan.days * 86400;
    await c.query('UPDATE wallet_accounts SET balance=balance-$2,updated_at=now() WHERE account_id=$1', [account.id, plan.amount]);
    await c.query(`INSERT INTO wallet_ledger(account_id,vip_purchase_id,entry_type,amount,currency,description) VALUES($1,$2,'debit',$3,'IDR',$4)`, [account.id, purchase.id, plan.amount, `KeeyX VIP ${plan.days} hari`]);
    await c.query('UPDATE accounts SET vip_active=true,vip_expires_at=$2 WHERE id=$1', [account.id, expiry]);
    await c.query(`UPDATE wallet_vip_purchases SET status='paid',vip_expires_at=$2,paid_at=now() WHERE id=$1`, [purchase.id, expiry]);
    const updatedWallet = await c.query('SELECT balance FROM wallet_accounts WHERE account_id=$1', [account.id]);
    await c.query('COMMIT');
    return send(res, 200, { purchase: { ...publicWalletVipPurchase(purchase), status: 'paid', vip_expires_at: expiry }, balance: Number(updatedWallet.rows[0].balance), currency: 'IDR', replayed: false });
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}
function publicWalletVipPurchase(p) { return { id: p.id, plan_id: p.plan_id, amount: Number(p.amount), currency: p.currency, status: p.status, vip_expires_at: p.vip_expires_at || null, created_at: p.created_at, paid_at: p.paid_at || null }; }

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
async function getWalletTopupStatus(req,res,id) {
  const account=await authenticatedAccount(req);
  if(!account)return send(res,401,{error:'unauthorized'});
  const q=await pool.query(
    `SELECT id,amount,currency,status,provider,provider_order_id,manual_payment_reference,review_note,created_at,paid_at
     FROM wallet_topups WHERE id=$1 AND account_id=$2`,[id,account.id]);
  const topup=q.rows[0];
  if(!topup)return send(res,404,{error:'topup_not_found'});
  if(topup.status!=='pending'||topup.provider==='manual')return send(res,200,{topup:publicTopup(topup)});
  if(!midtransConfigured()||!topup.provider_order_id)return send(res,503,{error:'midtrans_not_configured'});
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
function publicTopup(t) {
  return {id:t.id,amount:Number(t.amount),currency:t.currency,status:t.status,provider:t.provider||null,
    payment_reference:t.manual_payment_reference||null,review_note:t.review_note||null,
    created_at:t.created_at,paid_at:t.paid_at||null};
}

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
          const plan = await getVipPlan(current.plan_id); if (!plan) throw new Error('Unknown stored VIP plan');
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
    const plan = await getVipPlan(order.plan_id); if (!plan) throw new Error('Unknown stored VIP plan');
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
      const plan = await getVipPlan(order.plan_id); if (!plan) throw new Error('unknown stored payment plan');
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

async function requireAdmin(req, res, minimumRole='viewer', allowMfaSetup=false) {
  const ip = String(req.socket?.remoteAddress || 'unknown').slice(0,128);
  const ipKey = createHmac('sha256', otpHmacSecret).update(ip).digest('hex');
  const rate = await pool.query(`INSERT INTO admin_rate_limits(bucket_key,window_started,count) VALUES($1,date_trunc('minute',now()),1) ON CONFLICT(bucket_key) DO UPDATE SET count=CASE WHEN admin_rate_limits.window_started < date_trunc('minute',now()) THEN 1 ELSE admin_rate_limits.count+1 END,window_started=CASE WHEN admin_rate_limits.window_started < date_trunc('minute',now()) THEN date_trunc('minute',now()) ELSE admin_rate_limits.window_started END RETURNING count`, [ipKey]);
  if (Number(rate.rows[0]?.count || 0) > 60) { await recordSecurityEvent(null,'admin.rate_limited','warning',ipKey,{}); send(res,429,{error:'admin_rate_limited',retry_after_seconds:60}); return null; }
  const account = await authenticatedAccount(req); if (!account) { await recordSecurityEvent(null,'admin.auth_failed','warning',ipKey,{}); send(res, 401, { error: 'unauthorized' }); return null; }
  const allow = new Set((env.ADMIN_EMAILS || '').split(',').map(x => x.trim().toLowerCase()).filter(Boolean));
  if (!allow.size) { send(res, 503, { error: 'admin_allowlist_not_configured' }); return null; }
  const q = await pool.query('SELECT email FROM accounts WHERE id=$1', [account.id]);
  const email=q.rows[0]?.email?.toLowerCase();
  if (!email || !allow.has(email)) { await recordSecurityEvent(account.id,'admin.allowlist_denied','warning',ipKey,{}); send(res, 403, { error: 'admin_forbidden' }); return null; }
  const roles = parseAdminRoles(); let role=roles.get(email);
  const staff = await pool.query('SELECT role,active FROM admin_staff WHERE account_id=$1',[account.id]);
  if (staff.rows[0]) { if (!staff.rows[0].active) { await recordSecurityEvent(account.id,'admin.disabled_staff_attempt','critical',ipKey,{}); send(res,403,{error:'admin_staff_disabled'}); return null; } role=staff.rows[0].role; }
  const rank={viewer:1,auditor:2,operator:3,approver:4,owner:5};
  if (!role || !(rank[role]>=rank[minimumRole])) { await recordSecurityEvent(account.id,'admin.role_denied','warning',ipKey,{required:minimumRole,actual:role||null}); send(res,403,{error:'admin_role_insufficient'}); return null; }
  const sec=await pool.query('SELECT totp_enabled,totp_secret_enc FROM admin_security WHERE account_id=$1',[account.id]);
  if (allowMfaSetup && sec.rows[0]?.totp_enabled) { send(res,409,{error:'mfa_already_enabled'}); return null; }
  if (!allowMfaSetup && (!sec.rows[0]?.totp_enabled || !verifyAdminTotp(account.id,sec.rows[0].totp_secret_enc,req.headers['x-keeyx-admin-totp']))) { await recordSecurityEvent(account.id,'admin.mfa_denied','critical',ipKey,{}); send(res,403,{error:'admin_mfa_required'}); return null; }
  await recordSecurityEvent(account.id,'admin.access_granted','info',ipKey,{role});
  return {...account,email,role};
}
function parseAdminRoles(){
  const out=new Map(); for(const item of (env.ADMIN_ROLE_MAP||'').split(',')){const [email,role]=item.trim().toLowerCase().split(':');if(email&&['viewer','auditor','operator','approver','owner'].includes(role))out.set(email,role);} return out;
}
function adminMfaKey(){const key=Buffer.from(env.ADMIN_MFA_ENCRYPTION_KEY||'','hex');if(key.length!==32)throw new Error('ADMIN_MFA_ENCRYPTION_KEY must be 64 hex chars');return key;}
function encryptAdminSecret(secret){const iv=randomBytes(12),cipher=createCipheriv('aes-256-gcm',adminMfaKey(),iv);const data=Buffer.concat([cipher.update(secret,'utf8'),cipher.final()]);return Buffer.concat([iv,cipher.getAuthTag(),data]).toString('base64');}
function decryptAdminSecret(value){const b=Buffer.from(value,'base64');if(b.length<29)throw new Error('invalid encrypted MFA secret');const decipher=createDecipheriv('aes-256-gcm',adminMfaKey(),b.subarray(0,12));decipher.setAuthTag(b.subarray(12,28));return Buffer.concat([decipher.update(b.subarray(28)),decipher.final()]).toString('utf8');}
function base32Encode(buf){const chars='ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';let bits=0,value=0,out='';for(const byte of buf){value=(value<<8)|byte;bits+=8;while(bits>=5){out+=chars[(value>>>(bits-5))&31];bits-=5;}}if(bits)out+=chars[(value<<(5-bits))&31];return out;}
function base32Decode(s){const chars='ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';let bits=0,value=0,out=[];for(const ch of s.replace(/=+$/,'').toUpperCase()){const n=chars.indexOf(ch);if(n<0)throw new Error('invalid base32');value=(value<<5)|n;bits+=5;if(bits>=8){out.push((value>>>(bits-8))&255);bits-=8;}}return Buffer.from(out);}
function totp(secret,step=Math.floor(Date.now()/30000)){const key=base32Decode(secret),msg=Buffer.alloc(8);msg.writeBigUInt64BE(BigInt(step));const h=createHmac('sha1',key).update(msg).digest(),o=h[h.length-1]&15;return String((h.readUInt32BE(o)&0x7fffffff)%1000000).padStart(6,'0');}
function verifyTotp(secret,code){if(typeof code!=='string'||!/^\d{6}$/.test(code))return false;for(let d=-1;d<=1;d++){const a=Buffer.from(totp(secret,Math.floor(Date.now()/30000)+d)),b=Buffer.from(code);if(a.length===b.length&&timingSafeEqual(a,b))return true;}return false;}
async function verifyAdminTotp(accountId,encrypted,code){if(!encrypted)return false;try{return verifyTotp(decryptAdminSecret(encrypted),code);}catch{return false;}}

async function adminBackupStatus(req, res) {
  const admin = await requireAdmin(req, res, 'auditor');
  if (!admin) return;
  try {
    const status = await readBackupStatusStore(env.BACKUP_STATUS_FILE || './data/backup-status.json');
    await auditAdmin(admin.id, 'backup.status.viewed', 'backup_status', null, { event_count: status.recent_events.length });
    send(res, 200, { status });
  } catch (error) {
    console.error('Admin backup status read failed:', error.message);
    send(res, 503, { error: 'backup_status_unavailable' });
  }
}

async function adminBackupAlerts(req, res) {
  const admin = await requireAdmin(req, res, 'auditor');
  if (!admin) return;
  try {
    const alerts = await readBackupAlertQueue(env);
    await auditAdmin(admin.id, 'backup.alerts.viewed', 'backup_alerts', null, alerts.summary);
    send(res, 200, { alerts });
  } catch (error) {
    console.error('Admin backup alerts read failed:', error.message);
    send(res, 503, { error: 'backup_alerts_unavailable' });
  }
}

async function adminBackupStorage(req, res) {
  const admin = await requireAdmin(req, res, 'auditor');
  if (!admin) return;
  try {
    const report = await collectStorageReport(env);
    await auditAdmin(admin.id, 'backup.storage.viewed', 'backup_storage', null, { backup_count: report.local.backup_count, capacity_status: report.metrics.capacity_status });
    send(res, 200, { report });
  } catch (error) {
    console.error('Admin backup storage report failed:', error.message);
    send(res, 503, { error: 'backup_storage_report_unavailable' });
  }
}

async function adminMfaSetup(req,res){const admin=await requireAdmin(req,res,'owner',true);if(!admin)return;const secret=base32Encode(randomBytes(20));await pool.query(`INSERT INTO admin_security(account_id,totp_secret_enc,totp_enabled,updated_at) VALUES($1,$2,false,now()) ON CONFLICT(account_id) DO UPDATE SET totp_secret_enc=EXCLUDED.totp_secret_enc,totp_enabled=false,updated_at=now() WHERE admin_security.totp_enabled=false`,[admin.id,encryptAdminSecret(secret)]);await auditAdmin(admin.id,'admin.mfa.setup_started','admin',admin.id,{});send(res,200,{secret,otpauth_url:`otpauth://totp/KeeyX:${encodeURIComponent(admin.email)}?secret=${secret}&issuer=KeeyX&algorithm=SHA1&digits=6&period=30`});}
async function adminMfaConfirm(req,res){const admin=await requireAdmin(req,res,'owner',true);if(!admin)return;const b=await body(req);const q=await pool.query('SELECT totp_secret_enc FROM admin_security WHERE account_id=$1',[admin.id]);if(!q.rows[0]?.totp_secret_enc)return send(res,409,{error:'mfa_setup_required'});if(!verifyTotp(decryptAdminSecret(q.rows[0].totp_secret_enc),b.code))return send(res,400,{error:'invalid_totp'});await pool.query('UPDATE admin_security SET totp_enabled=true,updated_at=now() WHERE account_id=$1',[admin.id]);await auditAdmin(admin.id,'admin.mfa.enabled','admin',admin.id,{});send(res,200,{enabled:true});}

async function recordSecurityEvent(accountId,event,severity,ipKey,details={}) {
  const inserted=await pool.query(`INSERT INTO admin_security_events(account_id,event,severity,ip_hash,details) VALUES($1,$2,$3,$4,$5::jsonb) RETURNING id,created_at`,[accountId,event,severity,ipKey,JSON.stringify(details)]);
  if(severity==='warning'||severity==='critical') {
    const config=await pool.query('SELECT severity,threshold,window_minutes,enabled FROM admin_alert_config WHERE severity=$1',[severity]);
    const c=config.rows[0];
    if(c?.enabled) {
      const count=await pool.query(`SELECT count(*)::int AS n FROM admin_security_events WHERE severity=$1 AND created_at>now()-($2::text||' minutes')::interval`,[severity,c.window_minutes]);
      if(Number(count.rows[0]?.n||0)>=Number(c.threshold)) {
        const dedupe=`${severity}:${Math.floor(Date.now()/(Number(c.window_minutes)*60000))}`;
        const incident=await pool.query(`INSERT INTO admin_security_incidents(fingerprint,severity,title,summary,event_count,status,first_event_at,last_event_at) VALUES($1,$2,$3,$4,$5,'open',$6,$6) ON CONFLICT(fingerprint) DO UPDATE SET event_count=admin_security_incidents.event_count+1,last_event_at=EXCLUDED.last_event_at,status=CASE WHEN admin_security_incidents.status='resolved' THEN 'open' ELSE admin_security_incidents.status END,resolved_by=CASE WHEN admin_security_incidents.status='resolved' THEN NULL ELSE admin_security_incidents.resolved_by END,resolved_at=CASE WHEN admin_security_incidents.status='resolved' THEN NULL ELSE admin_security_incidents.resolved_at END,updated_at=now() RETURNING id`,[dedupe,severity,severity==='critical'?'Peringatan keamanan kritis':'Aktivitas keamanan meningkat',`Ambang ${c.threshold} kejadian dalam ${c.window_minutes} menit tercapai.`,Number(count.rows[0].n),inserted.rows[0].created_at]);
        await pool.query(`INSERT INTO admin_alert_outbox(incident_id,recipient_email,subject,body) SELECT $1,trim(x),$2,$3 FROM unnest(string_to_array(coalesce($4,''),',')) x WHERE trim(x)<>'' ON CONFLICT DO NOTHING`,[incident.rows[0].id,`KeeyX security alert: ${severity}`,`Insiden #${incident.rows[0].id}: ${event}. Total kejadian dalam jendela: ${count.rows[0].n}. Buka Admin Security Alert Center untuk tindak lanjut.`,env.ADMIN_ALERT_EMAILS||'']);
      }
    }
  }
}
async function adminSecurityEvents(req,res) {
  const admin=await requireAdmin(req,res,'auditor'); if(!admin)return;
  const url=new URL(req.url,'http://localhost');
  const limit=Math.min(100,Math.max(1,Number(url.searchParams.get('limit')||50)));
  const q=await pool.query(`SELECT e.id,e.event,e.severity,e.details,e.created_at,a.email AS account_email FROM admin_security_events e LEFT JOIN accounts a ON a.id=e.account_id ORDER BY e.created_at DESC LIMIT $1`,[limit]);
  const summary=await pool.query(`SELECT severity,count(*)::int AS count FROM admin_security_events WHERE created_at>now()-interval '24 hours' GROUP BY severity`);
  send(res,200,{events:q.rows,summary:summary.rows});
}

async function adminSecurityAlerts(req,res){const admin=await requireAdmin(req,res,'auditor');if(!admin)return;const cfg=await pool.query('SELECT severity,threshold,window_minutes,enabled,updated_at FROM admin_alert_config ORDER BY severity');const pending=await pool.query(`SELECT count(*)::int AS count FROM admin_alert_outbox WHERE status='pending'`);send(res,200,{config:cfg.rows,pending_notifications:pending.rows[0]?.count||0});}
async function updateAdminSecurityAlertConfig(req,res){const admin=await requireAdmin(req,res,'owner');if(!admin)return;const b=await body(req);if(!Array.isArray(b.rules)||b.rules.length!==2)return send(res,400,{error:'two_severity_rules_required'});for(const r of b.rules){if(!['warning','critical'].includes(r.severity)||!Number.isInteger(r.threshold)||r.threshold<2||r.threshold>1000||!Number.isInteger(r.window_minutes)||r.window_minutes<1||r.window_minutes>1440||typeof r.enabled!=='boolean')return send(res,400,{error:'invalid_alert_rule'});}const c=await pool.connect();try{await c.query('BEGIN');for(const r of b.rules)await c.query(`INSERT INTO admin_alert_config(severity,threshold,window_minutes,enabled,updated_by,updated_at) VALUES($1,$2,$3,$4,$5,now()) ON CONFLICT(severity) DO UPDATE SET threshold=EXCLUDED.threshold,window_minutes=EXCLUDED.window_minutes,enabled=EXCLUDED.enabled,updated_by=EXCLUDED.updated_by,updated_at=now()`,[r.severity,r.threshold,r.window_minutes,r.enabled,admin.id]);await c.query('COMMIT');await auditAdmin(admin.id,'security.alert_config.updated','security',null,{rules:b.rules});send(res,200,{updated:true});}catch(e){await c.query('ROLLBACK');throw e;}finally{c.release();}}
async function adminSecurityIncidents(req,res){const admin=await requireAdmin(req,res,'auditor');if(!admin)return;const q=await pool.query(`SELECT i.*,a.email AS acknowledged_by_email FROM admin_security_incidents i LEFT JOIN accounts a ON a.id=i.acknowledged_by ORDER BY CASE i.status WHEN 'open' THEN 0 WHEN 'acknowledged' THEN 1 ELSE 2 END,i.last_event_at DESC LIMIT 100`);send(res,200,{incidents:q.rows});}
async function updateAdminSecurityIncident(req,res,id,action){const admin=await requireAdmin(req,res,'operator');if(!admin)return;const status=action==='acknowledge'?'acknowledged':'resolved';const q=await pool.query(`UPDATE admin_security_incidents SET status=$2,acknowledged_by=CASE WHEN $2='acknowledged' THEN $3 ELSE acknowledged_by END,acknowledged_at=CASE WHEN $2='acknowledged' THEN now() ELSE acknowledged_at END,resolved_by=CASE WHEN $2='resolved' THEN $3 ELSE resolved_by END,resolved_at=CASE WHEN $2='resolved' THEN now() ELSE resolved_at END,updated_at=now() WHERE id=$1 AND status<> 'resolved' RETURNING id,status`,[id,status,admin.id]);if(!q.rowCount)return send(res,404,{error:'incident_not_found_or_resolved'});await auditAdmin(admin.id,`security.incident.${action}`,'security_incident',String(id),{});send(res,200,{incident:q.rows[0]});}
async function drainAdminAlertOutbox(){if(!env.ADMIN_ALERT_EMAILS || !emailConfigured)return;const c=await pool.connect();try{await c.query('BEGIN');const q=await c.query(`SELECT id,recipient_email,subject,body FROM admin_alert_outbox WHERE status='pending' AND attempts<5 ORDER BY created_at LIMIT 10 FOR UPDATE SKIP LOCKED`);for(const row of q.rows){try{await sendEmail({to:row.recipient_email,subject:row.subject,text:row.body});await c.query(`UPDATE admin_alert_outbox SET status='sent',sent_at=now(),last_error=NULL WHERE id=$1`,[row.id]);}catch(e){await c.query(`UPDATE admin_alert_outbox SET attempts=attempts+1,last_error=$2,status=CASE WHEN attempts+1>=5 THEN 'failed' ELSE 'pending' END WHERE id=$1`,[row.id,String(e?.message||'mail_failed').slice(0,300)]);}}await c.query('COMMIT');}catch(e){await c.query('ROLLBACK');console.error('admin_alert_delivery_failed',e?.name||'Error');}finally{c.release();}}
setInterval(()=>void drainAdminAlertOutbox(),30000).unref();
startPromoSync(pool, env.PROMO_JSON_URL, globalThis.fetch, env.PROMO_JSON_TOKEN || ''); // promo VIP dari workflow "Atur Promo VIP" (semua paket)

async function auditAdmin(adminId, action, targetType, targetId, details={}, db=pool) {
  await db.query(`INSERT INTO admin_audit_log(admin_account_id,action,target_type,target_id,details) VALUES($1,$2,$3,$4,$5::jsonb)`, [adminId,action,targetType,targetId,JSON.stringify(details)]);
}
async function adminStaffList(req,res) {
  const admin=await requireAdmin(req,res,'owner'); if(!admin)return;
  const allowed=[...(env.ADMIN_EMAILS||'').split(',')].map(x=>x.trim().toLowerCase()).filter(Boolean);
  const q=await pool.query(`SELECT a.id AS account_id,a.email,s.role,s.active,s.updated_at
    FROM accounts a LEFT JOIN admin_staff s ON s.account_id=a.id WHERE lower(a.email)=ANY($1::text[]) ORDER BY a.email`,[allowed]);
  const envRoles=parseAdminRoles(); const rows=q.rows.map(x=>({...x,role:x.role||(envRoles.get(x.email)||'viewer'),active:x.active??true}));
  send(res,200,{staff:rows});
}
async function adminStaffUpdate(req,res) {
  const admin=await requireAdmin(req,res,'owner'); if(!admin)return;
  const b=await body(req); const email=String(b.email||'').trim().toLowerCase();
  const roles=['viewer','auditor','operator','approver','owner'];
  if(!/^\S+@\S+\.\S+$/.test(email)||!['set','disable'].includes(b.action)||(b.action==='set'&&!roles.includes(b.role))) return send(res,400,{error:'invalid_staff_change'});
  const allow=new Set((env.ADMIN_EMAILS||'').split(',').map(x=>x.trim().toLowerCase()).filter(Boolean));
  if(!allow.has(email)) return send(res,403,{error:'staff_must_be_server_allowlisted'});
  const target=await pool.query('SELECT id,email FROM accounts WHERE lower(email)=$1',[email]);
  if(!target.rowCount) return send(res,404,{error:'staff_account_not_found'});
  if(target.rows[0].id===admin.id && (b.action==='disable'||b.role!=='owner')) return send(res,409,{error:'cannot_demote_or_disable_self'});
  const c=await pool.connect();
  try {
    await c.query('BEGIN');
    if(b.action==='disable') await c.query(`INSERT INTO admin_staff(account_id,email,role,active,created_by,updated_by) VALUES($1,$2,$3,false,$4,$4) ON CONFLICT(account_id) DO UPDATE SET active=false,updated_by=EXCLUDED.updated_by,updated_at=now()`,[target.rows[0].id,email,'viewer',admin.id]);
    else await c.query(`INSERT INTO admin_staff(account_id,email,role,active,created_by,updated_by) VALUES($1,$2,$3,true,$4,$4) ON CONFLICT(account_id) DO UPDATE SET role=EXCLUDED.role,active=true,updated_by=EXCLUDED.updated_by,updated_at=now()`,[target.rows[0].id,email,b.role,admin.id]);
    await c.query(`INSERT INTO admin_audit_log(admin_account_id,action,target_type,target_id,details) VALUES($1,$2,'admin',$3,$4::jsonb)`,[admin.id,b.action==='disable'?'admin.staff.disabled':'admin.staff.role_updated',target.rows[0].id,JSON.stringify({email,role:b.role||null})]);
    await c.query('COMMIT'); send(res,200,{updated:true,email,active:b.action!=='disable',role:b.action==='set'?b.role:null});
  } catch(e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}

async function adminOverview(req,res) {
  const admin=await requireAdmin(req,res,'viewer'); if(!admin)return;
  const q=await pool.query(`SELECT (SELECT count(*) FROM accounts)::int AS accounts,(SELECT count(*) FROM accounts WHERE vip_active=true AND vip_expires_at>extract(epoch from now()))::int AS active_vip,(SELECT count(*) FROM payment_orders WHERE status='pending')::int AS pending_orders,(SELECT count(*) FROM payment_orders WHERE status='paid')::int AS paid_orders,(SELECT coalesce(sum(amount),0) FROM payment_orders WHERE status='paid')::bigint AS paid_idr,(SELECT count(*) FROM wallet_topups WHERE provider='manual' AND status='pending')::int AS pending_topups`);
  send(res,200,{overview:q.rows[0]});
}
async function adminOrders(req,res) {
  const admin=await requireAdmin(req,res,'viewer'); if(!admin)return;
  const url=new URL(req.url,'http://localhost'); const status=url.searchParams.get('status');
  if(status && !['pending','paid','failed'].includes(status)) return send(res,400,{error:'invalid_status'});
  const q=await pool.query(`SELECT p.id,p.account_id,a.email,p.plan_id,p.amount,p.currency,p.status,p.provider,p.created_at,p.paid_at FROM payment_orders p JOIN accounts a ON a.id=p.account_id WHERE ($1::text IS NULL OR p.status=$1) ORDER BY p.created_at DESC LIMIT 200`,[status||null]);
  send(res,200,{orders:q.rows.map(x=>({...x,amount:Number(x.amount)}))});
}
async function adminWalletTopups(req,res) {
  const admin=await requireAdmin(req,res,'viewer');if(!admin)return;
  const url=new URL(req.url,'http://localhost'),status=url.searchParams.get('status');
  if(status&&!['pending','paid','failed'].includes(status))return send(res,400,{error:'invalid_status'});
  const q=await pool.query(
    `SELECT w.id,w.account_id,a.email,w.amount,w.currency,w.status,w.manual_payer_name,w.manual_payment_reference,
      w.manual_note,w.created_at,w.reviewed_at,w.review_note
     FROM wallet_topups w JOIN accounts a ON a.id=w.account_id
     WHERE w.provider='manual' AND ($1::text IS NULL OR w.status=$1)
     ORDER BY CASE WHEN w.status='pending' THEN 0 ELSE 1 END,w.created_at DESC LIMIT 200`,
    [status||null]);
  send(res,200,{topups:q.rows.map(x=>({...x,amount:Number(x.amount)}))});
}
async function reviewManualWalletTopup(req,res,topupId,action) {
  const admin = await requireAdmin(req, res, 'approver');
  if (!admin) return;
  const b=await body(req),note=typeof b.note==='string'?b.note.trim():'';
  if(note.length>300||/[\r\n]/.test(note)||(action==='reject'&&note.length<3))
    return send(res,400,{error:'review_note_required'});
  const c=await pool.connect();
  try {
    await c.query('BEGIN');
    const selected=await c.query('SELECT * FROM wallet_topups WHERE id=$1 AND provider=$2 FOR UPDATE',[topupId,'manual']);
    const topup=selected.rows[0];
    if(!topup){await c.query('ROLLBACK');return send(res,404,{error:'manual_topup_not_found'});}
    if(topup.account_id===admin.id){await c.query('ROLLBACK');return send(res,403,{error:'self_approval_not_allowed'});}
    if(topup.status!=='pending'){await c.query('ROLLBACK');return send(res,409,{error:'topup_not_pending'});}
    if(action==='approve'){
      await c.query('INSERT INTO wallet_accounts(account_id,balance) VALUES($1,0) ON CONFLICT(account_id) DO NOTHING',[topup.account_id]);
      const wallet=await c.query('SELECT balance FROM wallet_accounts WHERE account_id=$1 FOR UPDATE',[topup.account_id]);
      if(!wallet.rowCount)throw new Error('Wallet account is missing');
      const previous=await c.query('SELECT id FROM wallet_ledger WHERE topup_id=$1',[topup.id]);
      if(previous.rowCount)throw new Error('Manual top-up already has a ledger credit');
      await c.query('UPDATE wallet_accounts SET balance=balance+$2,updated_at=now() WHERE account_id=$1',[topup.account_id,topup.amount]);
      await c.query(
        `INSERT INTO wallet_ledger(account_id,topup_id,entry_type,amount,currency,description)
         VALUES($1,$2,'credit',$3,'IDR','Top-up manual diverifikasi admin')`,
        [topup.account_id,topup.id,topup.amount]);
      await c.query(`UPDATE wallet_topups SET status='paid',reviewed_by=$2,reviewed_at=now(),review_note=$3,paid_at=now() WHERE id=$1`,
        [topup.id,admin.id,note||null]);
    } else if(action==='reject') {
      await c.query(`UPDATE wallet_topups SET status='failed',reviewed_by=$2,reviewed_at=now(),review_note=$3 WHERE id=$1`,
        [topup.id,admin.id,note]);
    } else {
      await c.query('ROLLBACK');return send(res,400,{error:'invalid_review_action'});
    }
    await c.query(
      `INSERT INTO admin_audit_log(admin_account_id,action,target_type,target_id,details)
       VALUES($1,$2,'wallet_topup',$3,$4::jsonb)`,
      [admin.id,action==='approve'?'wallet.topup.approved':'wallet.topup.rejected',topup.id,
       JSON.stringify({account_id:topup.account_id,amount:Number(topup.amount),currency:'IDR',note:note||null})]);
    const current=await c.query('SELECT balance FROM wallet_accounts WHERE account_id=$1',[topup.account_id]);
    await c.query('COMMIT');
    send(res,200,{updated:true,id:topup.id,status:action==='approve'?'paid':'failed',balance:Number(current.rows[0]?.balance||0)});
  } catch(error) {await c.query('ROLLBACK');throw error;}
  finally {c.release();}
}
async function adminAccounts(req,res) {
  const admin=await requireAdmin(req,res,'viewer'); if(!admin)return;
  const url=new URL(req.url,'http://localhost'); const email=(url.searchParams.get('email')||'').trim().toLowerCase();
  if(email.length<3 || email.length>254) return send(res,400,{error:'email_query_required'});
  const q=await pool.query(`SELECT id,email,created_at,vip_active,vip_expires_at FROM accounts WHERE lower(email) LIKE $1 ORDER BY created_at DESC LIMIT 50`,[`%${email.replace(/[\\%_]/g,'\\$&')}%`]);
  send(res,200,{accounts:q.rows.map(a=>({...a,vip_active:!!a.vip_active && Number(a.vip_expires_at)>epoch()}))});
}
async function adminCatalog(req,res) {
  const admin=await requireAdmin(req,res,'viewer'); if(!admin)return;
  const q=await pool.query(`SELECT c.plan_id,c.days,c.amount,p.id AS promotion_id,p.discount_percent,p.enabled,p.starts_at,p.ends_at FROM vip_catalog c LEFT JOIN vip_promotions p ON p.plan_id=c.plan_id ORDER BY c.days`);
  send(res,200,{currency:'IDR',plans:q.rows.map(x=>({...x,amount:Number(x.amount)}))});
}
async function updateAdminCatalog(req,res) {
  const admin=await requireAdmin(req,res,'operator'); if(!admin)return;
  const b=await body(req); if(!Array.isArray(b.plans)||b.plans.length!==PAYMENT_PLANS.length)return send(res,400,{error:'invalid_catalog'});
  for (const item of b.plans) {
    const base = PAYMENT_PLANS.find(p => p.id === item.id);
    const invalidPlan = !base || item.days !== base.days || !Number.isSafeInteger(item.amount) || item.amount < 1000 || item.amount > 100000000;
    const annualCapExceeded = item.id === 'vip-365d' && item.amount > 1200000;
    if (invalidPlan || annualCapExceeded) return send(res, 400, { error: 'invalid_plan' });
  }
  const c=await pool.connect();
  try { await c.query('BEGIN'); for(const item of b.plans){ await c.query('UPDATE vip_catalog SET amount=$2,updated_at=now() WHERE plan_id=$1',[item.id,item.amount]); } await c.query('COMMIT'); await auditAdmin(admin.id,'catalog.update','vip_catalog',null,{count:b.plans.length}); send(res,200,{updated:true,plans:await paymentPlans()}); }
  catch(e){await c.query('ROLLBACK');throw e;} finally{c.release();}
}
async function adminPromotions(req,res) {
  const admin=await requireAdmin(req,res,'viewer'); if(!admin)return;
  const q=await pool.query('SELECT id,plan_id,discount_percent,enabled,starts_at,ends_at,updated_at FROM vip_promotions ORDER BY updated_at DESC LIMIT 100'); send(res,200,{promotions:q.rows});
}
async function saveAdminPromotion(req,res) {
  const admin=await requireAdmin(req,res,'operator'); if(!admin)return;
  const b=await body(req); const plan=PAYMENT_PLANS.find(p=>p.id===b.plan_id);
  const discount=Number(b.discount_percent); const start=new Date(b.starts_at); const end=new Date(b.ends_at);
  if(!plan||!Number.isInteger(discount)||discount<0||discount>80||!Number.isFinite(start.getTime())||!Number.isFinite(end.getTime())||end<=start||typeof b.enabled!=='boolean')return send(res,400,{error:'invalid_promotion'});
  const q=await pool.query(`INSERT INTO vip_promotions(plan_id,discount_percent,enabled,starts_at,ends_at,updated_by,updated_at) VALUES($1,$2,$3,$4,$5,$6,now()) ON CONFLICT(plan_id) DO UPDATE SET discount_percent=EXCLUDED.discount_percent,enabled=EXCLUDED.enabled,starts_at=EXCLUDED.starts_at,ends_at=EXCLUDED.ends_at,updated_by=EXCLUDED.updated_by,updated_at=now() RETURNING *`,[plan.id,discount,b.enabled,start.toISOString(),end.toISOString(),admin.id]);
  await auditAdmin(admin.id,'promotion.upsert','vip_plan',plan.id,{discount_percent:discount,enabled:b.enabled}); send(res,200,{promotion:q.rows[0]});
}
async function adminAuditLog(req,res) {
  const admin=await requireAdmin(req,res,'auditor'); if(!admin)return;
  const url=new URL(req.url,'http://localhost');
  const limit=Math.min(100,Math.max(1,Number(url.searchParams.get('limit')||50)));
  const q=await pool.query(`SELECT l.id,l.action,l.target_type,l.target_id,l.details,l.created_at,a.email AS admin_email FROM admin_audit_log l JOIN accounts a ON a.id=l.admin_account_id ORDER BY l.created_at DESC LIMIT $1`,[limit]);
  send(res,200,{entries:q.rows});
}
async function adminApprovals(req,res) {
  const admin=await requireAdmin(req,res,'approver'); if(!admin)return;
  const q=await pool.query(`SELECT p.id,p.action,p.target_account_id,p.reason,p.expires_at,p.status,p.requested_at,a.email AS requested_by FROM admin_action_approvals p JOIN accounts a ON a.id=p.requested_by ORDER BY p.requested_at DESC LIMIT 100`);
  send(res,200,{approvals:q.rows});
}
async function adminSetVip(req,res,accountId) {
  const admin=await requireAdmin(req,res,'approver'); if(!admin)return;
  const b=await body(req); if(!['grant','revoke'].includes(b.action)||!isString(b.reason,300))return send(res,400,{error:'invalid_admin_vip_action'});
  const expiry=b.action==='grant'?Number(b.expires_at):0;
  if(b.action==='grant'&&(!Number.isSafeInteger(expiry)||expiry<=epoch()||expiry>epoch()+3660*86400))return send(res,400,{error:'invalid_expiry'});
  const target=await pool.query('SELECT id FROM accounts WHERE id=$1',[accountId]); if(!target.rowCount)return send(res,404,{error:'account_not_found'});
  const pending=await pool.query(`INSERT INTO admin_action_approvals(requested_by,action,target_account_id,reason,expires_at) VALUES($1,$2,$3,$4,$5) RETURNING id,status,requested_at`,[admin.id,b.action,accountId,b.reason,expiry]);
  await auditAdmin(admin.id,'vip.approval_requested','account',accountId,{approval_id:pending.rows[0].id,action:b.action,reason:b.reason});
  send(res,202,{approval_required:true,approval:pending.rows[0]});
}
async function approveAdminAction(req,res,approvalId) {
  const admin=await requireAdmin(req,res,'approver'); if(!admin)return;
  const c=await pool.connect();
  try {
    await c.query('BEGIN');
    const q=await c.query('SELECT * FROM admin_action_approvals WHERE id=$1 FOR UPDATE',[approvalId]); const item=q.rows[0];
    if(!item){await c.query('ROLLBACK');return send(res,404,{error:'approval_not_found'});}
    if(item.status!=='pending'){await c.query('ROLLBACK');return send(res,409,{error:'approval_not_pending'});}
    if(item.requested_by===admin.id){await c.query('ROLLBACK');return send(res,403,{error:'independent_approver_required'});}
    const account=await c.query('SELECT id FROM accounts WHERE id=$1 FOR UPDATE',[item.target_account_id]);
    if(!account.rowCount){await c.query('UPDATE admin_action_approvals SET status=' + "'rejected'" + ',decided_by=$2,decided_at=now() WHERE id=$1',[approvalId,admin.id]);await c.query('COMMIT');return send(res,404,{error:'account_not_found'});}
    await c.query('UPDATE accounts SET vip_active=$2,vip_expires_at=$3 WHERE id=$1',[item.target_account_id,item.action==='grant',Number(item.expires_at||0)]);
    await c.query(`UPDATE admin_action_approvals SET status='approved',decided_by=$2,decided_at=now() WHERE id=$1`,[approvalId,admin.id]);
    await c.query(`INSERT INTO admin_audit_log(admin_account_id,action,target_type,target_id,details) VALUES($1,'vip.change_approved','account',$2,$3::jsonb)`,[admin.id,item.target_account_id,JSON.stringify({approval_id:approvalId,requested_by:item.requested_by,action:item.action,reason:item.reason,expires_at:item.expires_at})]);
    await c.query('COMMIT');send(res,200,{approved:true,action:item.action});
  } catch(e){await c.query('ROLLBACK');throw e;} finally{c.release();}
}


async function googleSession(req, res) {
  if (!google) return send(res, 503, { error: 'google_auth_not_configured' });
  const b = await body(req); if (b.provider !== 'google' || !isString(b.identity_token, 16000)) return send(res, 400, { error: 'invalid_request' });
  let ticket; try { ticket = await google.verifyIdToken({ idToken: b.identity_token, audience: env.GOOGLE_WEB_CLIENT_ID }); } catch { return send(res, 401, { error: 'identity_rejected' }); }
  const p = ticket.getPayload(); if (!p?.sub || !p.email || p.email_verified !== true) return send(res, 401, { error: 'identity_rejected' });
  const c = await pool.connect(); try { await c.query('BEGIN');
    const q = await c.query(`INSERT INTO accounts(email,google_subject) VALUES($1,$2) ON CONFLICT(google_subject) DO UPDATE SET email=COALESCE(accounts.email,EXCLUDED.email) RETURNING id`, [p.email.toLowerCase(), p.sub]);
    const grant = await issueSession(c, q.rows[0].id); await c.query('COMMIT'); send(res, 200, grant);
  } catch (e) { await c.query('ROLLBACK'); throw e; } finally { c.release(); }
}
async function sendEmail({to,subject,text,html}) {
  if (env.RESEND_API_KEY) {
    const response = await globalThis.fetch('https://api.resend.com/emails', {
      method: 'POST',
      headers: { Authorization: `Bearer ${env.RESEND_API_KEY}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ from: emailFrom, to: [to], subject, text, ...(html ? { html } : {}) })
    });
    if (!response.ok) {
      const detail = await response.text().catch(() => '');
      console.error('resend_delivery_failed', response.status, detail.slice(0, 300));
      throw new Error('email_delivery_failed');
    }
    return response.json();
  }
  if (mailer) return mailer.sendMail({ from: emailFrom, to, subject, text, ...(html ? { html } : {}) });
  throw new Error('email_delivery_not_configured');
}
async function otpRequest(req, res) {
  if (!emailConfigured) return send(res, 503, { error: 'email_auth_not_configured' });
  // OTP HMAC must use a stable Railway secret; never issue a code signed with a
  // per-process random fallback that could change across restart or replicas.
  if (!env.OTP_HMAC_SECRET) return send(res, 503, { error: 'otp_secret_not_configured' });
  const b = await body(req); const email = typeof b.email === 'string' ? b.email.trim().toLowerCase() : '';
  if (!validEmail(email)) return send(res, 400, { error: 'invalid_email' });
  const code = String(randomInt(0, 1000000)).padStart(6, '0');
  const id = randomUUID();
  const expires = epoch() + otpTtl;
  const digest = otpDigest(id, email, code);

  // Serialize the per-email count-and-insert across every API replica.
  const otpClient = await pool.connect();
  try {
    await otpClient.query('BEGIN');
    await otpClient.query('SELECT pg_advisory_xact_lock(hashtextextended($1,0))', ['otp-request:' + email]);
    const recent = await otpClient.query(
      `SELECT count(*)::int AS n FROM otp_challenges
       WHERE email=$1 AND created_at > now()-interval '1 hour'`,
      [email]
    );
    if (Number(recent.rows[0]?.n || 0) >= 5) {
      await otpClient.query('ROLLBACK');
      return send(res, 429, { error: 'rate_limited' });
    }
    await otpClient.query(
      'INSERT INTO otp_challenges(id,email,code_hmac,expires_at) VALUES($1,$2,$3,$4)',
      [id, email, digest, expires]
    );
    await otpClient.query('COMMIT');
  } catch (error) {
    await otpClient.query('ROLLBACK').catch(() => {});
    throw error;
  } finally {
    otpClient.release();
  }
  const minutes = Math.max(1, Math.floor(otpTtl / 60));
  const text = [
    'VERIFIKASI AKUN KEEYX',
    '',
    code,
    '',
    `Kode berlaku ${minutes} menit.`,
    'Di Gmail, tekan dan tahan angka kode di atas lalu pilih Salin.',
    'Kembali ke aplikasi KeeyX dan tekan tombol Tempel OTP.',
    '',
    'Jangan bagikan kode ini kepada siapa pun. Tim KeeyX tidak akan meminta kode OTP Anda.'
  ].join('\n');
  const html = `<!doctype html>
<html lang="id">
  <body style="margin:0;padding:24px 12px;background:#120d0f;color:#f8eeee;font-family:Arial,Helvetica,sans-serif;">
    <div style="display:none;max-height:0;overflow:hidden;opacity:0;">Kode verifikasi akun KeeyX Anda. Berlaku ${minutes} menit.</div>
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="max-width:560px;margin:0 auto;background:#211719;border:1px solid #563039;border-radius:16px;">
      <tr><td style="padding:28px 26px 10px;text-align:center;">
        <div style="font-size:12px;font-weight:bold;letter-spacing:3px;color:#e4a0a8;">KEEYX</div>
        <h1 style="margin:14px 0 8px;font-size:24px;line-height:1.25;color:#fff4f4;">Verifikasi akun</h1>
        <p style="margin:0;color:#d7c5c8;font-size:14px;line-height:1.6;">Gunakan kode berikut untuk masuk ke akun KeeyX.</p>
      </td></tr>
      <tr><td style="padding:22px 26px 14px;text-align:center;">
        <div style="display:inline-block;padding:18px 20px;background:#160f11;border:1px solid #8a3c49;border-radius:12px;color:#fff;font-family:Consolas,monospace;font-size:34px;font-weight:bold;letter-spacing:8px;line-height:1.2;">${code}</div>
        <p style="margin:14px 0 0;color:#e8b7bd;font-size:13px;">Berlaku selama <strong>${minutes} menit</strong>.</p>
      </td></tr>
      <tr><td style="padding:14px 26px 24px;">
        <div style="padding:16px;background:#2b1d20;border-radius:10px;color:#eadde0;font-size:13px;line-height:1.7;">
          <strong style="color:#fff;">Cara menyalin kode</strong><br>
          1. Di Gmail, tekan dan tahan angka kode di atas, lalu pilih <strong>Salin</strong>.<br>
          2. Kembali ke aplikasi KeeyX, lalu tekan <strong>Tempel OTP</strong>.
        </div>
        <p style="margin:18px 0 0;color:#b9a6aa;font-size:12px;line-height:1.6;">Demi keamanan, jangan bagikan kode ini kepada siapa pun. Tim KeeyX tidak akan pernah meminta kode OTP Anda.</p>
      </td></tr>
    </table>
    <p style="max-width:560px;margin:16px auto 0;text-align:center;color:#806f73;font-size:11px;">Email otomatis KeeyX. Abaikan pesan ini bila Anda tidak meminta kode masuk.</p>
  </body>
</html>`;
  try { await sendEmail({ to: email, subject: 'Kode verifikasi KeeyX', text, html }); }
  catch { await pool.query('DELETE FROM otp_challenges WHERE id=$1', [id]); return send(res, 503, { error: 'delivery_unavailable' }); }
  send(res, 200, { challenge_id: id, expires_at: expires });
}
async function otpVerify(req, res) {
  if (!env.OTP_HMAC_SECRET) return send(res, 503, { error: 'otp_secret_not_configured' });
  const b = await body(req); if (!isString(b.challenge_id, 256) || !/^\d{6,8}$/.test(b.code || '')) return send(res, 400, { error: 'invalid_request' });
  const c = await pool.connect(); try { await c.query('BEGIN');
    const q = await c.query('SELECT * FROM otp_challenges WHERE id=$1 FOR UPDATE', [b.challenge_id]); const ch = q.rows[0];
    if (!ch || ch.consumed_at || Number(ch.expires_at) < epoch() || ch.attempts >= otpMax) {
      await c.query('ROLLBACK');
      console.warn('otp_verify_rejected', {
        reason: 'challenge_invalid',
        found: Boolean(ch),
        consumed: Boolean(ch?.consumed_at),
        expired: Boolean(ch && Number(ch.expires_at) < epoch()),
        attempts_exhausted: Boolean(ch && ch.attempts >= otpMax)
      });
      return send(res, 401, { error: 'challenge_invalid' });
    }
    const expected = Buffer.from(ch.code_hmac);
    const actual = Buffer.from(otpDigest(ch.id, ch.email, b.code));
    if (expected.length !== actual.length || !timingSafeEqual(expected, actual)) {
      await c.query('UPDATE otp_challenges SET attempts=attempts+1 WHERE id=$1', [ch.id]);
      await c.query('COMMIT');
      console.warn('otp_verify_rejected', { reason: 'code_invalid', attempts: Number(ch.attempts) + 1 });
      return send(res, 401, { error: 'code_invalid' });
    }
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
async function logoutAll(req, res) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  const result = await pool.query(
    'UPDATE sessions SET revoked_at=now() WHERE account_id=$1 AND revoked_at IS NULL',
    [account.id]
  );
  send(res, 200, { revoked: true, sessions_revoked: Number(result.rowCount || 0) });
}

async function onlineCanonicalRoster(client, masterRoster) {
  const versionQ = await client.query(`SELECT catalog_version FROM competitive_player_baselines WHERE active=true ORDER BY created_at DESC,catalog_version DESC LIMIT 1`);
  const version = versionQ.rows[0]?.catalog_version;
  if (!version) return { eligible:false, reason:'canonical_catalog_unavailable' };
  const baselineQ = await client.query(`SELECT card_id,serial_id,player_data,active FROM competitive_player_baselines WHERE catalog_version=$1 AND active=true`, [version]);
  return normalizeMasterLeagueRosterForOnline(masterRoster, baselineQ.rows);
}
async function getAllRankProfile(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const q=await pool.query(`SELECT club_id,club_name,roster_snapshot,roster_sha256,updated_at
    FROM all_rank_profiles WHERE account_id=$1 LIMIT 1`,[account.id]);
  if(!q.rowCount) return send(res,200,{profile:null});
  const row=q.rows[0];
  return send(res,200,{profile:{
    club_id:row.club_id,club_name:row.club_name,
    player_count:Array.isArray(row.roster_snapshot)?row.roster_snapshot.length:0,
    players:row.roster_snapshot,roster_sha256:row.roster_sha256,
    updated_at:row.updated_at
  }});
}
async function saveAllRankProfile(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const b=await body(req);
  const clubId=String(b.club_id||'').trim();
  if(!/^[A-Za-z0-9._:-]{1,80}$/.test(clubId)) return send(res,400,{error:'official_club_required'});
  const c=await pool.connect();
  try {
    await c.query('BEGIN');
    const baseline=await c.query(`WITH latest_catalog AS (
        SELECT catalog_version FROM competitive_player_baselines
        WHERE active=true ORDER BY created_at DESC,catalog_version DESC LIMIT 1
      )
      SELECT card_id,serial_id,player_data,active
      FROM competitive_player_baselines
      WHERE active=true AND catalog_version=(SELECT catalog_version FROM latest_catalog)
        AND player_data->>'club_id'=$1
      ORDER BY card_id,serial_id LIMIT 30`,[clubId]);
    if(baseline.rowCount!==30) { await c.query('ROLLBACK'); return send(res,422,{error:'official_club_roster_must_have_30'}); }
    const masterRoster=baseline.rows.map(p=>({card_id:p.card_id,serial_id:p.serial_id}));
    const roster=await onlineCanonicalRoster(c,masterRoster);
    if(!roster.eligible || roster.players.length!==30) { await c.query('ROLLBACK'); return send(res,422,{error:roster.reason||'official_roster_must_have_30'}); }
    const clubName=String(baseline.rows[0]?.player_data?.club_name||baseline.rows[0]?.player_data?.team_name||'').trim();
    if(!clubName || clubName.length>40) { await c.query('ROLLBACK'); return send(res,422,{error:'official_club_name_invalid'}); }
    const digest=sha(JSON.stringify(roster.players));
    await c.query(`INSERT INTO all_rank_profiles(account_id,club_id,club_name,roster_snapshot,roster_sha256)
      VALUES($1,$2,$3,$4::jsonb,$5)
      ON CONFLICT(account_id) DO UPDATE SET club_id=EXCLUDED.club_id,club_name=EXCLUDED.club_name,
        roster_snapshot=EXCLUDED.roster_snapshot,roster_sha256=EXCLUDED.roster_sha256,updated_at=now()`,
      [account.id,clubId,clubName,JSON.stringify(roster.players),digest]);
    await c.query('COMMIT');
    return send(res,200,{status:'saved',club_id:clubId,club_name:clubName,player_count:30,source:'server_official_catalog'});
  } catch(e) { await c.query('ROLLBACK').catch(()=>{}); throw e; } finally { c.release(); }
}
async function onlineCatalogClubs(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const q=await pool.query(`WITH latest_catalog AS (
      SELECT catalog_version FROM competitive_player_baselines
      WHERE active=true ORDER BY created_at DESC,catalog_version DESC LIMIT 1
    )
    SELECT player_data->>'club_id' AS club_id,
      COALESCE(NULLIF(player_data->>'club_name',''),NULLIF(player_data->>'team_name','')) AS club_name,
      count(DISTINCT card_id||':'||serial_id)::int AS player_count
    FROM competitive_player_baselines
    WHERE active=true AND catalog_version=(SELECT catalog_version FROM latest_catalog)
      AND player_data ? 'club_id'
      AND COALESCE(NULLIF(player_data->>'club_name',''),NULLIF(player_data->>'team_name','')) IS NOT NULL
    GROUP BY player_data->>'club_id',COALESCE(NULLIF(player_data->>'club_name',''),NULLIF(player_data->>'team_name',''))
    HAVING count(DISTINCT card_id||':'||serial_id)>=30 ORDER BY club_name LIMIT 500`);
  return send(res,200,{clubs:q.rows.map(r=>({club_id:r.club_id,club_name:r.club_name,player_count:Number(r.player_count)})),source:'server_official_catalog'});
}
async function onlineCatalogPlayers(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost');
  const clubId=String(url.searchParams.get('club_id')||'').trim();
  const term=String(url.searchParams.get('q')||'').trim().slice(0,80);
  if(!isString(clubId,80)) return send(res,400,{error:'official_club_required'});
  const versionQ=await pool.query(`SELECT catalog_version FROM competitive_player_baselines
    WHERE active=true ORDER BY created_at DESC,catalog_version DESC LIMIT 1`);
  const version=versionQ.rows[0]?.catalog_version;
  if(!version) return send(res,503,{error:'official_player_catalog_unavailable'});
  const q=await pool.query(`SELECT card_id,serial_id,player_data FROM competitive_player_baselines
    WHERE catalog_version=$1 AND active=true AND player_data->>'club_id'=$2
      AND ($3='' OR player_data->>'name' ILIKE $4 OR player_data->>'position' ILIKE $4)
    ORDER BY player_data->>'name',card_id,serial_id LIMIT 500`,[version,clubId,term,`%${term}%`]);
  return send(res,200,{catalog_version:version,club_id:clubId,source:'official_keeyx_catalog',players:q.rows.map(row=>({
    key:`${row.card_id}:${row.serial_id}`,card_id:row.card_id,serial_id:row.serial_id,
    club_id:String(row.player_data?.club_id||''),
    name:String(row.player_data?.name||'Pemain resmi'),
    position:String(row.player_data?.position||''),overall:Number(row.player_data?.overall||0)
  }))});
}
async function registerSystemLeague(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const b=await body(req);
  if (!isString(String(b.club_id||''),80)) return send(res,400,{error:'official_club_required'});
  const c=await pool.connect();
  try {
    await c.query('BEGIN');
    const baseline=await c.query(`WITH latest_catalog AS (
        SELECT catalog_version FROM competitive_player_baselines
        WHERE active=true ORDER BY created_at DESC,catalog_version DESC LIMIT 1
      )
      SELECT card_id,serial_id,player_data,active
      FROM competitive_player_baselines
      WHERE active=true AND catalog_version=(SELECT catalog_version FROM latest_catalog)
      ORDER BY card_id,serial_id`);
    const clubRows=baseline.rows.filter(p=>String(p.player_data?.club_id??'')===String(b.club_id));
    if(clubRows.length<30) { await c.query('ROLLBACK'); return send(res,422,{error:'official_club_roster_must_have_30'}); }
    let roster;
    if(Array.isArray(b.squad_player_keys) || Array.isArray(b.matchday_player_keys)) {
      roster=buildOfficialOnlineSquad({
        squadPlayerKeys:b.squad_player_keys,
        matchdayPlayerKeys:b.matchday_player_keys,
        baselineRows:baseline.rows,
        clubId:String(b.club_id)
      });
      if(!roster.eligible) { await c.query('ROLLBACK'); return send(res,422,{error:roster.reason}); }
    } else {
      const masterRoster=clubRows.slice(0,30).map(p=>({card_id:p.card_id,serial_id:p.serial_id}));
      roster=await onlineCanonicalRoster(c,masterRoster);
      if(!roster.eligible || roster.players.length!==30) { await c.query('ROLLBACK'); return send(res,422,{error:roster.reason||'official_roster_must_have_30'}); }
    }
    const clubName=String(clubRows[0]?.player_data?.club_name||clubRows[0]?.player_data?.team_name||'').trim();
    if(!clubName || clubName.length>40) { await c.query('ROLLBACK'); return send(res,400,{error:'official_club_required'}); }
    const matchdayKeys=Array.isArray(roster.matchday_player_keys)?roster.matchday_player_keys:[];
    const already=await c.query(`SELECT l.id,l.name,l.division,l.status AS league_status,s.id AS season_id,s.season_no,m.club_name FROM online_league_members m JOIN online_league_seasons s ON s.id=m.season_id JOIN online_leagues l ON l.id=s.league_id WHERE m.account_id=$1 AND s.status IN ('forming','active') ORDER BY s.created_at DESC LIMIT 1`,[account.id]);
    if(already.rowCount) { await c.query('ROLLBACK'); return send(res,200,{league:already.rows[0],already_registered:true,roster_normalized:true}); }
    const division=initialDivisionForNewEntrant();
    await c.query('SELECT pg_advisory_xact_lock($1,$2)',[74021,division]);
    let target=await c.query(`SELECT l.id,l.name,l.division,s.id AS season_id,s.season_no FROM online_leagues l JOIN online_league_seasons s ON s.league_id=l.id WHERE l.is_system=true AND l.division=$1 AND l.status='forming' AND s.status='forming' AND (SELECT count(*) FROM online_league_members m WHERE m.season_id=s.id)<20 ORDER BY l.created_at LIMIT 1 FOR UPDATE OF l,s`,[division]);
    if(!target.rowCount) {
      const seqQ=await c.query(`SELECT count(*)::int AS n FROM online_leagues WHERE is_system=true AND division=$1`,[division]);
      const poolNo=seqQ.rows[0].n+1, code=makeLeagueCode(randomBytes(8));
      const league=await c.query(`INSERT INTO online_leagues(code,name,division,status,created_by,is_system,pool_no) VALUES($1,$2,$3,'forming',NULL,true,$4) RETURNING id,name,division`,[code,`KeeyX Division ${division} • League ${poolNo}`,division,poolNo]);
      const season=await c.query(`INSERT INTO online_league_seasons(league_id,season_no,status) VALUES($1,1,'forming') RETURNING id,season_no`,[league.rows[0].id]);
      target={rows:[{...league.rows[0],season_id:season.rows[0].id,season_no:season.rows[0].season_no}],rowCount:1};
    }
    const entryDebit = await debitGm(c, {
      accountId: account.id, amount: REGULAR_LEAGUE_ENTRY_FEE_GM,
      idempotencyKey: `online-league-entry:${target.rows[0].season_id}:${account.id}`,
      description: 'Biaya masuk liga reguler',
      referenceType: 'online_league_season', referenceId: String(target.rows[0].season_id)
    });
    if (entryDebit.error === 'insufficient_gm') {
      await c.query('ROLLBACK');
      return send(res, 409, { error: 'insufficient_gm', required: REGULAR_LEAGUE_ENTRY_FEE_GM, balance: entryDebit.balance, currency: 'GM' });
    }
    const digest=sha(JSON.stringify(roster.players));
    await c.query(`INSERT INTO online_league_members(season_id,account_id,club_name,roster_snapshot,roster_sha256,matchday_player_keys)
      VALUES($1,$2,$3,$4::jsonb,$5,$6::jsonb)`,[target.rows[0].season_id,account.id,clubName,JSON.stringify(roster.players),digest,JSON.stringify(matchdayKeys)]);
    await c.query(`INSERT INTO online_league_standings(season_id,account_id) VALUES($1,$2)`,[target.rows[0].season_id,account.id]);
    const membersQ=await c.query(`SELECT account_id FROM online_league_members WHERE season_id=$1 ORDER BY joined_at,account_id`,[target.rows[0].season_id]);
    if (membersQ.rowCount === 20) {
      const rounds=buildRoundRobinFixtures(membersQ.rows.map(row=>String(row.account_id)));
      for (let ri=0;ri<rounds.length;ri++) {
        const schedule=scheduleLeagueRound(ri+1);
        for (const fixture of rounds[ri])
          await c.query(`INSERT INTO online_league_fixtures(season_id,round_no,home_account,away_account,scheduled_at)
            VALUES($1,$2,$3,$4,
              (date_trunc('day', now() AT TIME ZONE 'Asia/Jakarta')
                + make_interval(days=>$5,hours=>$6)) AT TIME ZONE 'Asia/Jakarta')`,
            [target.rows[0].season_id,ri+1,fixture.home,fixture.away,schedule.day+1,LEAGUE_KICKOFF_HOURS_WIB[schedule.slot]]);
      }
      await c.query(`UPDATE online_league_seasons SET status='active',starts_at=now(),ends_at=now()+interval '14 days' WHERE id=$1`,[target.rows[0].season_id]);
      await c.query(`UPDATE online_leagues SET status='active' WHERE id=$1`,[target.rows[0].id]);
    }
    await c.query('COMMIT');
    return send(res,201,{league:target.rows[0],division,roster_normalized:true,system_managed:true,roster_source:'server_official_catalog',squad_size:roster.players.length,matchday_size:matchdayKeys.length,starters:matchdayKeys.slice(0,11),substitutes:matchdayKeys.slice(11),entry_fee_gm:REGULAR_LEAGUE_ENTRY_FEE_GM,gm_balance:entryDebit.balance});
  } catch(e) { await c.query('ROLLBACK'); if(e.code==='23505') return send(res,409,{error:'already_registered'}); throw e; }
  finally { c.release(); }
}
async function finalizeOnlineLeagueSeason(client, seasonId) {
  const seasonQ=await client.query(`SELECT s.id,s.league_id,s.season_no,s.status,s.ends_at,l.division,l.is_system
    FROM online_league_seasons s JOIN online_leagues l ON l.id=s.league_id
    WHERE s.id=$1 FOR UPDATE OF s,l`,[seasonId]);
  const season=seasonQ.rows[0]; if(!season || !season.is_system || season.status==='completed') return false;
  // A 14-day season must not close early, even if all fixtures were reported ahead of schedule.
  if(!season.ends_at || new Date(season.ends_at).getTime()>Date.now()) return false;
  const counts=await client.query(`SELECT count(*)::int AS total,
    count(*) FILTER (WHERE status='played')::int AS played
    FROM online_league_fixtures WHERE season_id=$1`,[seasonId]);
  if(counts.rows[0].total!==380 || counts.rows[0].played!==380) return false;
  const standings=await client.query(`SELECT st.account_id,st.points,(st.goals_for-st.goals_against) AS gd,st.goals_for,st.won,
    row_number() OVER (ORDER BY st.points DESC,(st.goals_for-st.goals_against) DESC,st.goals_for DESC,st.won DESC,st.account_id ASC) AS position,
    m.club_name,m.roster_snapshot,m.roster_sha256,m.matchday_player_keys
    FROM online_league_standings st JOIN online_league_members m
      ON m.season_id=st.season_id AND m.account_id=st.account_id
    WHERE st.season_id=$1 ORDER BY position`,[seasonId]);
  if(standings.rowCount!==20) throw new Error('invalid_league_standings_count');
  // Age each server-owned roster once when this season is finalized. This runs
  // in the same transaction as completion, so retries cannot double-advance age.
  for (const row of standings.rows) {
    const currentRoster = Array.isArray(row.roster_snapshot) ? row.roster_snapshot : [];
    const nextRoster = ageRosterForNextSeason(currentRoster);
    const nextRosterHash = sha(JSON.stringify(nextRoster));
    await client.query(`UPDATE online_league_members
      SET roster_snapshot=$3::jsonb,roster_sha256=$4
      WHERE season_id=$1 AND account_id=$2`,
      [seasonId,row.account_id,JSON.stringify(nextRoster),nextRosterHash]);
    row.roster_snapshot = nextRoster;
    row.roster_sha256 = nextRosterHash;
  }
  const destinations=[];
  for(const row of standings.rows) {
    const movement=classifyLeagueMovement(Number(row.position),Number(season.division));
    const nextDivision=nextDivisionForMovement(Number(season.division),movement);
    const saved=await client.query(`INSERT INTO online_league_movements(season_id,account_id,final_position,movement,next_division)
      VALUES($1,$2,$3,$4,$5) ON CONFLICT(season_id,account_id) DO UPDATE SET
      final_position=EXCLUDED.final_position,movement=EXCLUDED.movement,next_division=EXCLUDED.next_division
      RETURNING next_season_id,applied_at`,[seasonId,row.account_id,row.position,movement,nextDivision]);
    destinations.push({row,nextDivision,alreadyApplied:!!saved.rows[0]?.applied_at});
  }
  // Individual awards have no minimum appearance threshold. Only positive goals/assists
  // qualify those categories; Player of the Season requires a recorded rating.
  const individualAwards = [
    { category:'top_scorer', prize:10_000_000, sql:`SELECT * FROM online_player_season_stats
      WHERE season_id=$1 AND goals=(SELECT MAX(goals) FROM online_player_season_stats WHERE season_id=$1)
        AND goals>0 ORDER BY player_key`, metric:'goals', title:'Top Skor Liga' },
    { category:'top_assist', prize:8_000_000, sql:`SELECT * FROM online_player_season_stats
      WHERE season_id=$1 AND assists=(SELECT MAX(assists) FROM online_player_season_stats WHERE season_id=$1)
        AND assists>0 ORDER BY player_key`, metric:'assists', title:'Top Assist Liga' },
    { category:'player_of_season', prize:12_000_000, sql:`SELECT * FROM online_player_season_stats
      WHERE season_id=$1 AND matches>0
        AND rating_sum/NULLIF(matches,0)=(SELECT MAX(rating_sum/NULLIF(matches,0))
          FROM online_player_season_stats WHERE season_id=$1 AND matches>0)
      ORDER BY player_key`, metric:'rating_sum', title:'Pemain Terbaik Musim Ini' }
  ];
  for (const award of individualAwards) {
    const winners=await client.query(award.sql,[seasonId]);
    for (const player of winners.rows) {
      const metricValue=award.metric==='rating_sum'?Number(player.rating_sum)/Number(player.matches):Number(player[award.metric]);
      const saved=await client.query(`INSERT INTO online_player_season_awards
        (season_id,category,player_key,player_name,club,metric_value,prize_gm)
        VALUES($1,$2,$3,$4,$5,$6,$7) ON CONFLICT(season_id,category,player_key) DO NOTHING
        RETURNING player_key`,
        [seasonId,award.category,player.player_key,player.name,player.club,metricValue,award.prize]);
      if(saved.rowCount) {
        const clubMember=await client.query(`SELECT account_id FROM online_league_members
          WHERE season_id=$1 AND lower(club_name)=lower($2) LIMIT 1`,[seasonId,player.club]);
        if(clubMember.rowCount) await creditGm(client,{
          accountId:clubMember.rows[0].account_id,amount:award.prize,entryType:'reward',
          idempotencyKey:`online-league-individual:${seasonId}:${award.category}:${player.player_key}`,
          description:`Hadiah ${award.title}: ${player.name}`,
          referenceType:'online_league_season',referenceId:String(seasonId)
        });
      }
    }
  }
  // Division 1 European qualification is awarded from the final table, once per season.
  if (Number(season.division) === 1) {
    for (const row of standings.rows) {
      const position = Number(row.position);
      const competition = position <= 4 ? 'UCL' : position <= 8 ? 'UEL' : null;
      if (!competition) continue;
      await client.query(`INSERT INTO online_competition_qualifications
        (season_id,account_id,competition,final_position,club_name,roster_snapshot)
        VALUES($1,$2,$3,$4,$5,$6::jsonb)
        ON CONFLICT(season_id,account_id,competition) DO NOTHING`,
        [seasonId,row.account_id,competition,position,row.club_name,JSON.stringify(row.roster_snapshot)]);
    }
  }
  // Award competitive points and the configured one-time GM league prize.
  for (const item of destinations) {
    const row=item.row, movement=classifyLeagueMovement(Number(row.position),Number(season.division));
    const position=Number(row.position);
    const rewardPoints=seasonRewardPoints(position,movement);
    const award=await client.query(`INSERT INTO online_league_season_awards
      (season_id,account_id,final_position,movement,reward_points)
      VALUES($1,$2,$3,$4,$5) ON CONFLICT(season_id,account_id) DO NOTHING RETURNING account_id`,
      [seasonId,row.account_id,position,movement,rewardPoints]);
    if(award.rowCount) {
      await client.query(`INSERT INTO online_league_account_totals
        (account_id,seasons_played,titles,podiums,promotions,relegations,reward_points)
        VALUES($1,1,$2,$3,$4,$5,$6)
        ON CONFLICT(account_id) DO UPDATE SET
          seasons_played=online_league_account_totals.seasons_played+1,
          titles=online_league_account_totals.titles+EXCLUDED.titles,
          podiums=online_league_account_totals.podiums+EXCLUDED.podiums,
          promotions=online_league_account_totals.promotions+EXCLUDED.promotions,
          relegations=online_league_account_totals.relegations+EXCLUDED.relegations,
          reward_points=online_league_account_totals.reward_points+EXCLUDED.reward_points,
          updated_at=now()`,
        [row.account_id,position===1?1:0,position<=3?1:0,movement==='promotion_candidate'?1:0,movement==='relegation_candidate'?1:0,rewardPoints]);
      const prizeGm = LEAGUE_PRIZE_GM[position] || 0;
      if(prizeGm > 0) await creditGm(client, {
        accountId: row.account_id, amount: prizeGm, entryType: 'reward',
        idempotencyKey: `online-league-prize:${seasonId}:${row.account_id}`,
        description: `Hadiah liga online posisi ${position}`,
        referenceType: 'online_league_season', referenceId: String(seasonId)
      });
    }
  }
  await client.query(`UPDATE online_league_seasons SET status='completed',ends_at=now() WHERE id=$1`,[seasonId]);
  await client.query(`UPDATE online_leagues SET status='completed' WHERE id=$1`,[season.league_id]);

  // Move each club into a KeeyX-managed forming pool at its earned division.
  for (const item of destinations) {
    if(item.alreadyApplied) continue;
    const row=item.row, division=item.nextDivision;
    await client.query('SELECT pg_advisory_xact_lock($1,$2)',[74022,division]);
    let target=await client.query(`SELECT l.id,l.name,l.division,l.pool_no,s.id AS season_id
      FROM online_leagues l JOIN online_league_seasons s ON s.league_id=l.id
      WHERE l.is_system=true AND l.division=$1 AND l.status='forming' AND s.status='forming'
        AND (SELECT count(*) FROM online_league_members mm WHERE mm.season_id=s.id)<20
      ORDER BY l.pool_no,l.created_at LIMIT 1 FOR UPDATE OF l,s`,[division]);
    if(!target.rowCount) {
      const seq=await client.query(`SELECT COALESCE(MAX(pool_no),0)::int+1 AS n FROM online_leagues WHERE is_system=true AND division=$1`,[division]);
      const code=makeLeagueCode(randomBytes(8));
      const league=await client.query(`INSERT INTO online_leagues(code,name,division,status,created_by,is_system,pool_no)
        VALUES($1,$2,$3,'forming',NULL,true,$4) RETURNING id,name,division,pool_no`,
        [code,`KeeyX Division ${division} - League ${seq.rows[0].n}`,division,seq.rows[0].n]);
      const next=await client.query(`INSERT INTO online_league_seasons(league_id,season_no,status)
        VALUES($1,1,'forming') RETURNING id`,[league.rows[0].id]);
      target={rows:[{...league.rows[0],season_id:next.rows[0].id}],rowCount:1};
    }
    await client.query(`INSERT INTO online_league_members(season_id,account_id,club_name,roster_snapshot,roster_sha256,matchday_player_keys)
      VALUES($1,$2,$3,$4::jsonb,$5,$6::jsonb) ON CONFLICT(season_id,account_id) DO NOTHING`,
      [target.rows[0].season_id,row.account_id,row.club_name,JSON.stringify(row.roster_snapshot),row.roster_sha256,
       JSON.stringify(Array.isArray(row.matchday_player_keys)?row.matchday_player_keys:[])]);
    await client.query(`INSERT INTO online_league_standings(season_id,account_id) VALUES($1,$2) ON CONFLICT DO NOTHING`,
      [target.rows[0].season_id,row.account_id]);
    await client.query(`UPDATE online_league_movements SET next_season_id=$3,applied_at=now()
      WHERE season_id=$1 AND account_id=$2 AND applied_at IS NULL`,
      [seasonId,row.account_id,target.rows[0].season_id]);
    const memberQ=await client.query(`SELECT account_id FROM online_league_members WHERE season_id=$1 ORDER BY joined_at,account_id`,[target.rows[0].season_id]);
    if(memberQ.rowCount===20) {
      const rounds=buildRoundRobinFixtures(memberQ.rows.map(x=>String(x.account_id)));
      for(let ri=0;ri<rounds.length;ri++) {
        const schedule=scheduleLeagueRound(ri+1);
        for(const f of rounds[ri])
          await client.query(`INSERT INTO online_league_fixtures(season_id,round_no,home_account,away_account,scheduled_at)
            VALUES($1,$2,$3,$4,now()+make_interval(days=>$5,hours=>$6)) ON CONFLICT DO NOTHING`,
            [target.rows[0].season_id,ri+1,f.home,f.away,schedule.day+1,LEAGUE_KICKOFF_HOURS_WIB[schedule.slot]]);
      }
      await client.query(`UPDATE online_league_seasons SET status='active',starts_at=now(),ends_at=now()+interval '14 days' WHERE id=$1`,[target.rows[0].season_id]);
      await client.query(`UPDATE online_leagues SET status='active' WHERE id=$1`,[target.rows[0].id]);
    }
  }
  return true;
}
async function notifyOnlineLeagueSeasonCompleted(seasonId) {
  const individual = await pool.query(`SELECT a.category,a.player_name,a.club,a.metric_value,a.prize_gm,m.account_id
    FROM online_player_season_awards a
    JOIN online_league_members m ON m.season_id=a.season_id AND lower(m.club_name)=lower(a.club)
    WHERE a.season_id=$1 ORDER BY a.category,a.player_name`,[seasonId]);
  for (const award of individual.rows) {
    const label=award.category==='top_scorer'?'Top Skor':award.category==='top_assist'?'Top Assist':'Pemain Terbaik';
    void sendPushToAccount(award.account_id,'LEAGUE_AWARD',`Pemainmu meraih ${label}!`,
      `${award.player_name} (${award.club}) memenangkan ${label}. Hadiah ${Number(award.prize_gm).toLocaleString('id-ID')} GM.`,
      {season_id:seasonId,category:award.category,player_name:award.player_name});
  }
  const q = await pool.query(`SELECT m.account_id,m.final_position,m.movement,m.next_division,
      a.reward_points,COALESCE(gm.amount,0)::bigint AS prize_gm
    FROM online_league_movements m
    LEFT JOIN online_league_season_awards a ON a.season_id=m.season_id AND a.account_id=m.account_id
    LEFT JOIN gm_ledger gm ON gm.account_id=m.account_id AND gm.idempotency_key=('online-league-prize:'||m.season_id||':'||m.account_id)
    WHERE m.season_id=$1 ORDER BY m.final_position`,[seasonId]);
  for (const row of q.rows) {
    const movement = row.movement === 'promotion_candidate' ? `Promosi ke Divisi ${row.next_division}`
      : row.movement === 'relegation_candidate' ? `Degradasi ke Divisi ${row.next_division}` : 'Bertahan di divisi';
    const prize = Number(row.prize_gm) > 0 ? ` Hadiah: ${Number(row.prize_gm).toLocaleString('id-ID')} GM.` : '';
    void sendPushToAccount(row.account_id,'LEAGUE','Musim Liga Online selesai',
      `Posisi akhir: ${row.final_position}. ${movement}.${prize}`,
      {season_id:seasonId,position:row.final_position,movement:row.movement,next_division:row.next_division});
  }
}

// Server-owned scheduler: resolves due league fixtures even when neither club is online.
let leagueSimulationRunning = false;
async function simulateDueOnlineLeagueFixtures() {
  if (leagueSimulationRunning) return;
  leagueSimulationRunning = true;
  try {
    for (let processed = 0; processed < 20; processed++) {
      const client = await pool.connect();
      let found = false;
      let completedFixture = null;
      try {
        await client.query('BEGIN');
        const due = await client.query(`SELECT f.id,f.season_id,f.home_account,f.away_account,
            hm.roster_snapshot AS home_roster,am.roster_snapshot AS away_roster
          FROM online_league_fixtures f
          JOIN online_league_seasons s ON s.id=f.season_id
          JOIN online_league_members hm ON hm.season_id=f.season_id AND hm.account_id=f.home_account
          JOIN online_league_members am ON am.season_id=f.season_id AND am.account_id=f.away_account
          WHERE f.status='scheduled' AND f.scheduled_at<=now() AND s.status='active'
          ORDER BY f.scheduled_at,f.id
          LIMIT 1 FOR UPDATE OF f SKIP LOCKED`);
        if (!due.rowCount) {
          await client.query('COMMIT');
          break;
        }
        found = true;
        const fixture = due.rows[0];
        const result = simulateScheduledFixture(fixture);
        let seasonFinalized = false;
        completedFixture = { ...fixture, home_score: result.home_score, away_score: result.away_score };
        const updated = await client.query(`UPDATE online_league_fixtures
          SET status='played',home_score=$2,away_score=$3,played_at=now()
          WHERE id=$1 AND status='scheduled' RETURNING id`,
          [fixture.id,result.home_score,result.away_score]);
        if (updated.rowCount) {
          const sides = [
            { account:fixture.home_account, gf:result.home_score, ga:result.away_score },
            { account:fixture.away_account, gf:result.away_score, ga:result.home_score }
          ];
          for (const side of sides) {
            const won=side.gf>side.ga, drawn=side.gf===side.ga;
            await client.query(`UPDATE online_league_standings
              SET played=played+1,won=won+$3,drawn=drawn+$4,lost=lost+$5,
                  goals_for=goals_for+$6,goals_against=goals_against+$7,
                  points=points+$8,updated_at=now()
              WHERE season_id=$1 AND account_id=$2`,
              [fixture.season_id,side.account,won?1:0,drawn?1:0,(!won&&!drawn)?1:0,
                side.gf,side.ga,won?3:drawn?1:0]);
          }
          seasonFinalized = await finalizeOnlineLeagueSeason(client,fixture.season_id);
        }
        await client.query('COMMIT');
        if (updated.rowCount) {
          const scoreText = `${result.home_score}-${result.away_score}`;
          void sendPushToAccount(fixture.home_account,'MATCH','Hasil pertandingan tersedia',`Pertandingan Liga Online selesai (${scoreText}).`,{season_id:fixture.season_id,fixture_id:fixture.id});
          void sendPushToAccount(fixture.away_account,'MATCH','Hasil pertandingan tersedia',`Pertandingan Liga Online selesai (${scoreText}).`,{season_id:fixture.season_id,fixture_id:fixture.id});
        }
        if (seasonFinalized) await notifyOnlineLeagueSeasonCompleted(fixture.season_id);
      } catch (error) {
        await client.query('ROLLBACK').catch(()=>{});
        throw error;
      } finally {
        client.release();
      }
      if (completedFixture) {
        const scoreText = `${completedFixture.home_score}-${completedFixture.away_score}`;
        const payload = { season_id: completedFixture.season_id, fixture_id: completedFixture.id };
        void sendPushToAccount(completedFixture.home_account,'MATCH','Hasil pertandingan Liga Online',`Laga selesai otomatis: ${scoreText}. Buka KeeyX untuk melihat hasil.`,payload);
        void sendPushToAccount(completedFixture.away_account,'MATCH','Hasil pertandingan Liga Online',`Laga selesai otomatis: ${scoreText}. Buka KeeyX untuk melihat hasil.`,payload);
        const status = await pool.query(`SELECT status FROM online_league_seasons WHERE id=$1`,[completedFixture.season_id]);
        if (status.rows[0]?.status === 'completed') {
          const members = await pool.query(`SELECT account_id FROM online_league_members WHERE season_id=$1`,[completedFixture.season_id]);
          for (const member of members.rows) {
            void sendPushToAccount(member.account_id,'LEAGUE','Musim Liga Online selesai','Klasemen akhir, hadiah GM, promosi, dan degradasi sudah diproses.',{season_id:completedFixture.season_id});
          }
        }
      }
      if (!found) break;
    }
    // Also check ended seasons with no newly due fixture (for example, if all
    // fixtures were completed early or the final fixture was already marked played).
    const ended = await pool.query(`SELECT id FROM online_league_seasons
      WHERE status='active' AND ends_at<=now() ORDER BY ends_at,id LIMIT 50`);
    for (const row of ended.rows) {
      const client = await pool.connect();
      try {
        await client.query('BEGIN');
        const finalized = await finalizeOnlineLeagueSeason(client,row.id);
        await client.query('COMMIT');
        if (finalized) await notifyOnlineLeagueSeasonCompleted(row.id);
      } catch (error) {
        await client.query('ROLLBACK').catch(()=>{});
        throw error;
      } finally {
        client.release();
      }
    }
  } finally {
    leagueSimulationRunning = false;
  }
}
const leagueSimulationTimer = setInterval(() => {
  void simulateDueOnlineLeagueFixtures().catch(error =>
    console.error('Online league simulation failed:',error?.message||error));
}, 15000);
leagueSimulationTimer.unref();

async function onlineLeagueMovements(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'); const seasonId=url.searchParams.get('season_id');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const member=await pool.query(`SELECT 1 FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]);
  if(!member.rowCount) return send(res,404,{error:'league_not_found'});
  const q=await pool.query(`SELECT m.account_id,m.final_position,m.movement,m.next_division,m.next_season_id,m.applied_at,s.status AS season_status
    FROM online_league_movements m JOIN online_league_seasons s ON s.id=m.season_id
    WHERE m.season_id=$1 ORDER BY m.final_position`,[seasonId]);
  return send(res,200,{movements:q.rows});
}

async function onlineLeagueStats(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'); const seasonId=url.searchParams.get('season_id');
  if(seasonId && !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  if(seasonId) {
    const member=await pool.query(`SELECT 1 FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]);
    if(!member.rowCount) return send(res,404,{error:'league_not_found'});
    const q=await pool.query(`SELECT a.final_position,a.movement,a.reward_points,a.awarded_at,
      s.season_no,s.status AS season_status,s.starts_at,s.ends_at,l.division,l.name AS league_name
      FROM online_league_season_awards a JOIN online_league_seasons s ON s.id=a.season_id
      JOIN online_leagues l ON l.id=s.league_id
      WHERE a.season_id=$1 AND a.account_id=$2`,[seasonId,account.id]);
    if(!q.rowCount) return send(res,404,{error:'season_report_not_found'});
    const [leaders,clubSummary,standings]=await Promise.all([
      pool.query(`SELECT player_key,name,club,SUM(goals)::int AS goals,SUM(assists)::int AS assists,
        SUM(matches)::int AS matches,SUM(appearances)::int AS appearances,
        SUM(clean_sheets)::int AS clean_sheets,SUM(yellow_cards)::int AS yellow_cards,
        SUM(red_cards)::int AS red_cards,SUM(saves)::int AS saves,
        ROUND(SUM(rating_sum)/NULLIF(SUM(matches),0),1) AS rating
        FROM online_player_season_stats WHERE season_id=$1 GROUP BY player_key,name,club
        HAVING SUM(matches)>0 ORDER BY goals DESC,assists DESC,matches ASC LIMIT 50`,[seasonId]),
      pool.query(`SELECT club,COUNT(DISTINCT player_key)::int AS players,SUM(goals)::int AS goals,
        SUM(assists)::int AS assists,SUM(matches)::int AS player_appearances,
        ROUND(SUM(rating_sum)/NULLIF(SUM(matches),0),1) AS avg_rating
        FROM online_player_season_stats WHERE season_id=$1 GROUP BY club
        ORDER BY goals DESC,assists DESC,club ASC LIMIT 20`,[seasonId]),
      pool.query(`SELECT st.account_id,m.club_name,st.played,st.won,st.drawn,st.lost,
        st.goals_for,st.goals_against,(st.goals_for-st.goals_against) AS goal_difference,st.points,
        a.final_position,a.movement,a.reward_points
        FROM online_league_standings st JOIN online_league_members m
          ON m.season_id=st.season_id AND m.account_id=st.account_id
        LEFT JOIN online_league_season_awards a ON a.season_id=st.season_id AND a.account_id=st.account_id
        WHERE st.season_id=$1
        ORDER BY st.points DESC,(st.goals_for-st.goals_against) DESC,st.goals_for DESC,st.won DESC,m.club_name ASC`,[seasonId])
    ]);
    return send(res,200,{season:q.rows[0],report:{
      top_scorers:leaders.rows.map(x=>({...x,rating:Number(x.rating)})),
      club_summary:clubSummary.rows.map(x=>({...x,avg_rating:Number(x.avg_rating)})),
      standings:standings.rows
    }});
  }
  const [totals,history]=await Promise.all([
    pool.query(`SELECT seasons_played,titles,podiums,promotions,relegations,reward_points
      FROM online_league_account_totals WHERE account_id=$1`,[account.id]),
    pool.query(`SELECT a.final_position,a.movement,a.reward_points,a.awarded_at,s.season_no,l.division,l.name AS league_name
      FROM online_league_season_awards a JOIN online_league_seasons s ON s.id=a.season_id
      JOIN online_leagues l ON l.id=s.league_id WHERE a.account_id=$1
      ORDER BY a.awarded_at DESC LIMIT 50`,[account.id])
  ]);
  return send(res,200,{totals:totals.rows[0]||{seasons_played:0,titles:0,podiums:0,promotions:0,relegations:0,reward_points:0},history:history.rows});
}

async function proposeOnlineTransfer(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const b=await body(req);
  if(!b || !/^[0-9a-f-]{36}$/i.test(String(b.season_id||'')) || !/^\d{1,20}$/.test(String(b.to_account||'')) || !/^[A-Za-z0-9._:-]{1,160}:\d{1,20}$/.test(String(b.player_key||'')) || !Number.isSafeInteger(Number(b.transfer_fee)) || Number(b.transfer_fee)<0 || Number(b.transfer_fee)>1000000000) return send(res,400,{error:'invalid_transfer_request'});
  if(String(b.to_account)===String(account.id)) return send(res,400,{error:'same_club_transfer'});
  const q=await pool.query(`SELECT m.roster_snapshot,m.club_name,l.division,s.status FROM online_league_members m JOIN online_league_seasons s ON s.id=m.season_id JOIN online_leagues l ON l.id=s.league_id WHERE m.season_id=$1 AND m.account_id=$2`,[b.season_id,account.id]);
  if(!q.rowCount) return send(res,404,{error:'league_not_found'});
  if(q.rows[0].status==='active') return send(res,409,{error:'league_roster_locked_until_season_end'});
  if(q.rows[0].status!=='forming') return send(res,409,{error:'season_not_open'});
  const target=await pool.query(`SELECT 1 FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[b.season_id,b.to_account]);
  if(!target.rowCount) return send(res,404,{error:'target_club_not_found'});
  const roster=Array.isArray(q.rows[0].roster_snapshot)?q.rows[0].roster_snapshot:[];
  const player=roster.find(x=>`${x.card_id}:${x.serial_id}`===b.player_key);
  if(!player) return send(res,404,{error:'player_not_owned'});
  try {
    const offer=await pool.query(`INSERT INTO online_player_transfer_offers(season_id,from_account,to_account,player_key,transfer_fee) VALUES($1,$2,$3,$4,$5) RETURNING id,status,expires_at,transfer_fee`,[b.season_id,account.id,b.to_account,b.player_key,Number(b.transfer_fee)]);
    void sendPushToAccount(b.to_account,'TRANSFER','Penawaran transfer baru',`Klub ${q.rows[0].club_name || 'lawan'} mengirim penawaran pemain.`,{season_id:b.season_id,offer_id:offer.rows[0].id});
    return send(res,201,{offer:offer.rows[0],player_name:String(player.player?.name||player.player?.short_name||'Player')});
  } catch(e) { if(e.code==='23505') return send(res,409,{error:'player_transfer_pending'}); throw e; }
}
async function resolveOnlineTransfer(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const b=await body(req); if(!b || !/^[0-9a-f-]{36}$/i.test(String(b.offer_id||'')) || !['accept','reject'].includes(b.decision)) return send(res,400,{error:'invalid_transfer_decision'});
  const c=await pool.connect();
  try {
    await c.query('BEGIN');
    const oq=await c.query(`SELECT * FROM online_player_transfer_offers WHERE id=$1 FOR UPDATE`,[b.offer_id]);
    if(!oq.rowCount){await c.query('ROLLBACK');return send(res,404,{error:'offer_not_found'});}
    const o=oq.rows[0];
    if(b.decision==='accept') {
      const activeSeason=await c.query(`SELECT status FROM online_league_seasons WHERE id=$1 FOR UPDATE`,[o.season_id]);
      if(activeSeason.rows[0]?.status==='active'){await c.query('ROLLBACK');return send(res,409,{error:'league_roster_locked_until_season_end'});}
    }
    if(String(o.to_account)!==String(account.id)){await c.query('ROLLBACK');return send(res,403,{error:'not_transfer_recipient'});}
    if(o.status!=='pending'){await c.query('ROLLBACK');return send(res,409,{error:'offer_already_resolved'});}
    if(new Date(o.expires_at).getTime()<=Date.now()){await c.query(`UPDATE online_player_transfer_offers SET status='expired',resolved_at=now() WHERE id=$1`,[o.id]);await c.query('COMMIT');return send(res,410,{error:'offer_expired'});}
    if(b.decision==='reject') {await c.query(`UPDATE online_player_transfer_offers SET status='rejected',resolved_at=now() WHERE id=$1`,[o.id]);await c.query('COMMIT');void sendPushToAccount(o.from_account,'TRANSFER','Penawaran transfer ditolak','Klub tujuan menolak penawaran pemain.',{offer_id:o.id});return send(res,200,{status:'rejected'});}
    const members=await c.query(`SELECT account_id,club_name,roster_snapshot FROM online_league_members WHERE season_id=$1 AND account_id=ANY($2::bigint[]) ORDER BY account_id FOR UPDATE`,[o.season_id,[o.from_account,o.to_account]]);
    if(members.rowCount!==2){await c.query('ROLLBACK');return send(res,409,{error:'club_membership_changed'});}
    const src=members.rows.find(x=>String(x.account_id)===String(o.from_account)), dst=members.rows.find(x=>String(x.account_id)===String(o.to_account));
    const sr=Array.isArray(src.roster_snapshot)?src.roster_snapshot:[], dr=Array.isArray(dst.roster_snapshot)?dst.roster_snapshot:[];
    const idx=sr.findIndex(x=>`${x.card_id}:${x.serial_id}`===o.player_key);
    if(idx<0){await c.query('ROLLBACK');return send(res,409,{error:'player_no_longer_owned'});}
    if(dr.some(x=>`${x.card_id}:${x.serial_id}`===o.player_key)){await c.query('ROLLBACK');return send(res,409,{error:'player_already_in_target_roster'});}
    if(sr.length<=11){await c.query('ROLLBACK');return send(res,409,{error:'source_roster_minimum_size'});}
    const fee=Number(o.transfer_fee||0);
    const budgetRows=await c.query(`SELECT account_id,balance FROM online_league_club_budgets WHERE season_id=$1 AND account_id=ANY($2::bigint[]) ORDER BY account_id FOR UPDATE`,[o.season_id,[o.from_account,o.to_account]]);
    if(budgetRows.rowCount!==2){await c.query('ROLLBACK');return send(res,409,{error:'club_budget_missing'});}
    const buyerBudget=budgetRows.rows.find(x=>String(x.account_id)===String(o.to_account));
    const sellerBudget=budgetRows.rows.find(x=>String(x.account_id)===String(o.from_account));
    if(Number(buyerBudget.balance)<fee){await c.query('ROLLBACK');return send(res,409,{error:'insufficient_transfer_budget',required:fee,available:Number(buyerBudget.balance)});}
    if(Number(sellerBudget.balance)+fee>1000000000000){await c.query('ROLLBACK');return send(res,409,{error:'seller_budget_limit'});}
    const [card,serial]=o.player_key.split(':');
    const baseline=await c.query(`SELECT player_data FROM competitive_player_baselines WHERE card_id=$1 AND serial_id=$2 AND active=true ORDER BY catalog_version DESC LIMIT 1`,[card,serial]);
    if(!baseline.rowCount){await c.query('ROLLBACK');return send(res,409,{error:'canonical_player_baseline_missing'});}
    const moved={card_id:card,serial_id:serial,player:baseline.rows[0].player_data};
    sr.splice(idx,1); dr.push(moved);
    const sh=createHash('sha256').update(JSON.stringify(sr)).digest('hex'), dh=createHash('sha256').update(JSON.stringify(dr)).digest('hex');
    await c.query(`UPDATE online_league_members SET roster_snapshot=$3::jsonb,roster_sha256=$4 WHERE season_id=$1 AND account_id=$2`,[o.season_id,o.from_account,JSON.stringify(sr),sh]);
    await c.query(`UPDATE online_league_members SET roster_snapshot=$3::jsonb,roster_sha256=$4 WHERE season_id=$1 AND account_id=$2`,[o.season_id,o.to_account,JSON.stringify(dr),dh]);
    const div=await c.query(`SELECT division FROM online_leagues l JOIN online_league_seasons s ON s.league_id=l.id WHERE s.id=$1`,[o.season_id]);
    await c.query(`INSERT INTO online_player_transfers(season_id,division,player_key,player_name,from_account,to_account,from_club,to_club,transfer_type) VALUES($1,$2,$3,$4,$5,$6,$7,$8,'club_move')`,[o.season_id,div.rows[0].division,o.player_key,String(baseline.rows[0].player_data.name||baseline.rows[0].player_data.short_name||'Player'),o.from_account,o.to_account,src.club_name,dst.club_name]);
    if(fee>0){
      await c.query(`UPDATE online_league_club_budgets SET balance=balance-$3,updated_at=now() WHERE season_id=$1 AND account_id=$2`,[o.season_id,o.to_account,fee]);
      await c.query(`UPDATE online_league_club_budgets SET balance=balance+$3,updated_at=now() WHERE season_id=$1 AND account_id=$2`,[o.season_id,o.from_account,fee]);
    }
    await c.query(`UPDATE online_player_transfer_offers SET status='accepted',resolved_at=now() WHERE id=$1`,[o.id]);
    await c.query('COMMIT'); void sendPushToAccount(o.from_account,'TRANSFER','Transfer pemain diterima',`${dst.club_name} menerima penawaran pemain.`,{offer_id:o.id}); void sendPushToAccount(o.to_account,'TRANSFER','Transfer pemain selesai',`Pemain dari ${src.club_name} masuk ke skuad klub.`,{offer_id:o.id}); return send(res,200,{status:'accepted',player_key:o.player_key,from_club:src.club_name,to_club:dst.club_name,transfer_fee:fee,rosters_updated:true,canonical_values:true,budgets_updated:true});
  } catch(e) {await c.query('ROLLBACK');throw e;} finally {c.release();}
}

async function onlineTransferBudget(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'), seasonId=url.searchParams.get('season_id');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const q=await pool.query(`SELECT b.balance FROM online_league_club_budgets b JOIN online_league_members m ON m.season_id=b.season_id AND m.account_id=b.account_id WHERE b.season_id=$1 AND b.account_id=$2`,[seasonId,account.id]);
  if(!q.rowCount) return send(res,404,{error:'club_budget_not_found'});
  return send(res,200,{season_id:seasonId,balance:Number(q.rows[0].balance),currency:'KX'});
}

async function onlineLeagueContracts(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'), seasonId=url.searchParams.get('season_id');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const member=await pool.query(`SELECT roster_snapshot FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]);
  if(!member.rowCount) return send(res,404,{error:'league_not_found'});
  const [budget,contracts]=await Promise.all([
    pool.query(`SELECT weekly_cap FROM online_league_wage_budgets WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]),
    pool.query(`SELECT player_key,weekly_wage,weeks_remaining,signed_at,updated_at FROM online_player_contracts WHERE season_id=$1 AND account_id=$2 ORDER BY weekly_wage DESC`,[seasonId,account.id])
  ]);
  const weeklyPayroll=contracts.rows.reduce((n,x)=>n+Number(x.weekly_wage),0);
  return send(res,200,{season_id:seasonId,currency:'KX',weekly_cap:Number(budget.rows[0]?.weekly_cap||1000000),weekly_payroll:weeklyPayroll,available_weekly:Number(budget.rows[0]?.weekly_cap||1000000)-weeklyPayroll,contracts:contracts.rows});
}

async function onlineLeagueContractAlerts(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'), seasonId=url.searchParams.get('season_id');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const member=await pool.query(`SELECT 1 FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]);
  if(!member.rowCount) return send(res,404,{error:'league_not_found'});
  const q=await pool.query(`SELECT player_key,weekly_wage,weeks_remaining,
    CASE WHEN weeks_remaining<=0 THEN 'expired' WHEN weeks_remaining<=4 THEN 'expiring_soon' ELSE 'active' END AS alert
    FROM online_player_contracts WHERE season_id=$1 AND account_id=$2 AND weeks_remaining<=4
    ORDER BY weeks_remaining ASC,player_key ASC`,[seasonId,account.id]);
  return send(res,200,{season_id:seasonId,alerts:q.rows,expiring_count:q.rows.filter(x=>Number(x.weeks_remaining)>0).length,expired_count:q.rows.filter(x=>Number(x.weeks_remaining)<=0).length,renewal_endpoint:'/v1/online/leagues/contracts/renew'});
}

async function signOnlinePlayerContract(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const b=await body(req);
  if(!b || !/^[0-9a-f-]{36}$/i.test(String(b.season_id||'')) || !/^[A-Za-z0-9._:-]{1,160}:\d{1,20}$/.test(String(b.player_key||'')) || !Number.isSafeInteger(Number(b.weekly_wage)) || Number(b.weekly_wage)<0 || Number(b.weekly_wage)>1000000000 || !Number.isInteger(Number(b.weeks_remaining)) || Number(b.weeks_remaining)<1 || Number(b.weeks_remaining)>260) return send(res,400,{error:'invalid_contract'});
  const c=await pool.connect();
  try {
    await c.query('BEGIN');
    const member=await c.query(`SELECT roster_snapshot FROM online_league_members WHERE season_id=$1 AND account_id=$2 FOR UPDATE`,[b.season_id,account.id]);
    if(!member.rowCount){await c.query('ROLLBACK');return send(res,404,{error:'league_not_found'});}
    const roster=Array.isArray(member.rows[0].roster_snapshot)?member.rows[0].roster_snapshot:[];
    if(!roster.some(x=>`${x.card_id}:${x.serial_id}`===b.player_key)){await c.query('ROLLBACK');return send(res,404,{error:'player_not_owned'});}
    const cap=await c.query(`SELECT weekly_cap FROM online_league_wage_budgets WHERE season_id=$1 AND account_id=$2 FOR UPDATE`,[b.season_id,account.id]);
    if(!cap.rowCount){await c.query('ROLLBACK');return send(res,409,{error:'wage_budget_missing'});}
    const current=await c.query(`SELECT COALESCE(SUM(weekly_wage),0)::bigint AS payroll,COALESCE(MAX(weekly_wage) FILTER (WHERE player_key=$3),0)::bigint AS old_wage FROM online_player_contracts WHERE season_id=$1 AND account_id=$2`,[b.season_id,account.id,b.player_key]);
    const payroll=Number(current.rows[0].payroll), oldWage=Number(current.rows[0].old_wage), nextPayroll=payroll-oldWage+Number(b.weekly_wage), weeklyCap=Number(cap.rows[0].weekly_cap);
    if(nextPayroll>weeklyCap){await c.query('ROLLBACK');return send(res,409,{error:'wage_cap_exceeded',weekly_cap:weeklyCap,current_payroll:payroll,requested_payroll:nextPayroll,available_weekly:weeklyCap-payroll+oldWage});}
    const saved=await c.query(`INSERT INTO online_player_contracts(season_id,account_id,player_key,weekly_wage,weeks_remaining) VALUES($1,$2,$3,$4,$5) ON CONFLICT(season_id,account_id,player_key) DO UPDATE SET weekly_wage=EXCLUDED.weekly_wage,weeks_remaining=EXCLUDED.weeks_remaining,updated_at=now() RETURNING player_key,weekly_wage,weeks_remaining,signed_at,updated_at`,[b.season_id,account.id,b.player_key,Number(b.weekly_wage),Number(b.weeks_remaining)]);
    await c.query('COMMIT');
    void sendPushToAccount(account.id,'CONTRACT','Kontrak pemain diperbarui',`Kontrak diperbarui untuk ${Number(b.weeks_remaining)} minggu.`,{season_id:b.season_id,player_key:b.player_key});
    return send(res,200,{contract:saved.rows[0],weekly_payroll:nextPayroll,weekly_cap:weeklyCap,available_weekly:weeklyCap-nextPayroll,currency:'KX'});
  } catch(e){await c.query('ROLLBACK');throw e;} finally {c.release();}
}

async function onlineTransferOffers(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'), seasonId=url.searchParams.get('season_id');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const member=await pool.query(`SELECT 1 FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]);
  if(!member.rowCount) return send(res,404,{error:'league_not_found'});
  const q=await pool.query(`SELECT o.id,o.player_key,o.status,o.created_at,o.expires_at,m.club_name AS from_club
    FROM online_player_transfer_offers o JOIN online_league_members m ON m.season_id=o.season_id AND m.account_id=o.from_account
    WHERE o.season_id=$1 AND o.to_account=$2 AND o.status='pending' ORDER BY o.created_at DESC LIMIT 50`,[seasonId,account.id]);
  return send(res,200,{offers:q.rows});
}

async function onlineLeagueTransfers(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'); const seasonId=url.searchParams.get('season_id');
  const playerKey=url.searchParams.get('player_key');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  if(playerKey && (playerKey.length>180 || playerKey.trim().length===0)) return send(res,400,{error:'invalid_player_key'});
  const member=await pool.query(`SELECT 1 FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]);
  if(!member.rowCount) return send(res,404,{error:'league_not_found'});
  const q=await pool.query(`SELECT t.id,t.division,t.player_key,t.player_name,t.from_club,t.to_club,t.transfer_type,t.recorded_at
    FROM online_player_transfers t WHERE t.season_id=$1 AND ($2::text IS NULL OR t.player_key=$2)
    ORDER BY t.recorded_at DESC,t.id DESC LIMIT 100`,[seasonId,playerKey||null]);
  return send(res,200,{transfers:q.rows});
}

async function onlineLeagueFixtures(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'); const seasonId=url.searchParams.get('season_id');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const member=await pool.query(`SELECT 1 FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]);
  if(!member.rowCount) return send(res,404,{error:'league_not_found'});
  const q=await pool.query(`SELECT f.id,f.round_no,f.home_account,f.away_account,hm.club_name AS home_club,am.club_name AS away_club,f.status,f.home_score,f.away_score,f.played_at,f.scheduled_at FROM online_league_fixtures f JOIN online_league_members hm ON hm.season_id=f.season_id AND hm.account_id=f.home_account JOIN online_league_members am ON am.season_id=f.season_id AND am.account_id=f.away_account WHERE f.season_id=$1 ORDER BY f.round_no,f.id`,[seasonId]);
  return send(res,200,{fixtures:q.rows});
}
async function onlineLeagueStandings(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'); const seasonId=url.searchParams.get('season_id');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const member=await pool.query(`SELECT 1 FROM online_league_members WHERE season_id=$1 AND account_id=$2`,[seasonId,account.id]);
  if(!member.rowCount) return send(res,404,{error:'league_not_found'});
  const q=await pool.query(`SELECT s.account_id,m.club_name,s.played,s.won,s.drawn,s.lost,s.goals_for,s.goals_against,(s.goals_for-s.goals_against) AS goal_difference,s.points FROM online_league_standings s JOIN online_league_members m ON m.season_id=s.season_id AND m.account_id=s.account_id WHERE s.season_id=$1 ORDER BY s.points DESC,(s.goals_for-s.goals_against) DESC,s.goals_for DESC,s.won DESC,m.club_name ASC`,[seasonId]);
  return send(res,200,{standings:q.rows});
}

async function myOnlineLeagueRoster(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost'),seasonId=url.searchParams.get('season_id');
  if(!seasonId || !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const q=await pool.query(`SELECT m.club_name,m.roster_snapshot,m.matchday_player_keys,s.status AS season_status,l.division
    FROM online_league_members m JOIN online_league_seasons s ON s.id=m.season_id
    JOIN online_leagues l ON l.id=s.league_id
    WHERE m.season_id=$1 AND m.account_id=$2`,[seasonId,account.id]);
  if(!q.rowCount) return send(res,404,{error:'league_not_found'});
  const players=Array.isArray(q.rows[0].roster_snapshot)?q.rows[0].roster_snapshot:[];
  const matchdayKeys=Array.isArray(q.rows[0].matchday_player_keys)?q.rows[0].matchday_player_keys:[];
  return send(res,200,{season_id:seasonId,club_name:q.rows[0].club_name,division:q.rows[0].division,
    season_status:q.rows[0].season_status,players:players.map(x=>({card_id:x.card_id,serial_id:x.serial_id,
      player:x.player||{}})),matchday_player_keys:matchdayKeys,
    starters:matchdayKeys.slice(0,11),substitutes:matchdayKeys.slice(11)});
}

async function myOnlineLeagues(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const q=await pool.query(`SELECT l.id,l.name,l.division,l.status AS league_status,s.id AS season_id,s.season_no,s.status AS season_status,m.club_name,(SELECT count(*)::int FROM online_league_members mm WHERE mm.season_id=s.id) AS member_count FROM online_league_members m JOIN online_league_seasons s ON s.id=m.season_id JOIN online_leagues l ON l.id=s.league_id WHERE m.account_id=$1 ORDER BY s.created_at DESC`,[account.id]);
  return send(res,200,{leagues:q.rows});
}

async function myOnlineCompetitionQualifications(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost');
  const seasonId=url.searchParams.get('season_id');
  if(seasonId && !/^[0-9a-f-]{36}$/i.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const params=[account.id]; let where='q.account_id=$1';
  if(seasonId){params.push(seasonId);where+=' AND q.season_id=$2';}
  const q=await pool.query(`SELECT q.competition,q.final_position,q.club_name,q.created_at,
      s.season_no,l.division,l.name AS league_name,q.season_id
    FROM online_competition_qualifications q
    JOIN online_league_seasons s ON s.id=q.season_id
    JOIN online_leagues l ON l.id=s.league_id
    WHERE ${where}
    ORDER BY q.created_at DESC,q.competition ASC LIMIT 50`,params);
  return send(res,200,{qualifications:q.rows,policy:{UCL:'division_1_positions_1_to_4',UEL:'division_1_positions_5_to_8'}});
}


async function getCloudCareerSaveUsage(req, res) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query(`SELECT COUNT(*)::bigint AS revision_count,
      COALESCE(SUM(payload_bytes),0)::bigint AS total_bytes,
      COUNT(DISTINCT slot_id)::bigint AS slot_count,
      COALESCE(MAX(payload_bytes),0)::bigint AS largest_save_bytes
    FROM cloud_career_saves WHERE account_id=$1`, [account.id]);
  const row = q.rows[0] || {};
  return send(res, 200, {
    revision_count: Number(row.revision_count || 0),
    total_bytes: Number(row.total_bytes || 0),
    slot_count: Number(row.slot_count || 0),
    largest_save_bytes: Number(row.largest_save_bytes || 0),
    max_save_bytes: 70 * 1024 * 1024,
    retention: 'all_revisions_retained_no_automatic_pruning'
  });
}

async function listCloudCareerSaves(req, res) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query(`SELECT DISTINCT ON (slot_id) slot_id,revision,payload_bytes,payload_sha256,created_at
    FROM cloud_career_saves WHERE account_id=$1 ORDER BY slot_id,revision DESC`, [account.id]);
  return send(res, 200, { saves: q.rows.map(row => ({
    slot_id: row.slot_id, revision: Number(row.revision), bytes: Number(row.payload_bytes),
    sha256: row.payload_sha256, updated_at: row.created_at
  })) });
}

async function listCloudCareerSaveRevisions(req, res, slot, beforeRaw = null) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!validCloudSaveSlot(slot)) return send(res, 400, { error: 'invalid_slot' });
  const beforeRevision = beforeRaw == null ? null : Number(beforeRaw);
  if (beforeRevision !== null && (!Number.isSafeInteger(beforeRevision) || beforeRevision < 1))
    return send(res, 400, { error: 'invalid_revision_cursor' });
  // Metadata-only cursor pagination. Payloads remain private and are fetched individually.
  const q = await pool.query(`SELECT revision,payload_bytes,payload_sha256,created_at
    FROM cloud_career_saves
    WHERE account_id=$1 AND slot_id=$2 AND ($3::bigint IS NULL OR revision < $3::bigint)
    ORDER BY revision DESC LIMIT 51`, [account.id, slot, beforeRevision]);
  const page = cloudSaveRevisionPage(q.rows);
  const revisions = page.rows.map(row => ({
    revision: Number(row.revision), bytes: Number(row.payload_bytes),
    sha256: row.payload_sha256, updated_at: row.created_at
  }));
  return send(res, 200, {
    slot_id: slot, revisions, has_more: page.hasMore,
    next_before_revision: page.nextBeforeRevision
  });
}

async function getCloudCareerSaveRevision(req, res, slot, revisionRaw) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!validCloudSaveSlot(slot)) return send(res, 400, { error: 'invalid_slot' });
  const revision = Number(revisionRaw);
  if (!Number.isSafeInteger(revision) || revision < 1)
    return send(res, 400, { error: 'invalid_revision' });
  const q = await pool.query(`SELECT revision,payload,payload_bytes,payload_sha256
    FROM cloud_career_saves WHERE account_id=$1 AND slot_id=$2 AND revision=$3 LIMIT 1`,
    [account.id, slot, revision]);
  if (!q.rowCount) return send(res, 404, { error: 'cloud_save_revision_not_found' });
  const row = q.rows[0];
  res.setHeader('Content-Type', 'application/gzip');
  res.setHeader('Content-Length', String(row.payload_bytes));
  res.setHeader('Content-Disposition', 'attachment; filename="KeeyX-' + slot + '-r' + row.revision + '.Xsave"');
  res.setHeader('X-KeeyX-Revision', String(row.revision));
  res.setHeader('X-KeeyX-SHA256', row.payload_sha256);
  res.setHeader('Cache-Control', 'no-store');
  res.writeHead(200).end(row.payload);
}

async function getCloudCareerSave(req, res, slot) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!validCloudSaveSlot(slot)) return send(res, 400, { error: 'invalid_slot' });
  const q = await pool.query(`SELECT revision,payload,payload_bytes,payload_sha256,created_at
    FROM cloud_career_saves WHERE account_id=$1 AND slot_id=$2
    ORDER BY revision DESC LIMIT 1`, [account.id, slot]);
  if (!q.rowCount) return send(res, 404, { error: 'cloud_save_not_found' });
  const row = q.rows[0];
  res.setHeader('Content-Type', 'application/gzip');
  res.setHeader('Content-Length', String(row.payload_bytes));
  res.setHeader('Content-Disposition', 'attachment; filename="KeeyX-' + slot + '.Xsave"');
  res.setHeader('X-KeeyX-Revision', String(row.revision));
  res.setHeader('X-KeeyX-SHA256', row.payload_sha256);
  res.setHeader('Cache-Control', 'no-store');
  res.writeHead(200).end(row.payload);
}

async function signCareerXsave(req, res) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!xsaveSigningPrivateKey) return send(res, 503, { error: 'xsave_signing_not_configured' });
  // Bound signing CPU and memory use per authenticated account, across server restarts.
  const quota = await pool.query(`INSERT INTO xsave_signing_rate_limits AS rl
      (account_id,minute_window,minute_count,day_window,day_count)
    VALUES($1,date_trunc('minute',now()),1,date_trunc('day',now()),1)
    ON CONFLICT(account_id) DO UPDATE SET
      minute_count=CASE WHEN rl.minute_window < date_trunc('minute',now()) THEN 1 ELSE rl.minute_count+1 END,
      minute_window=date_trunc('minute',now()),
      day_count=CASE WHEN rl.day_window < date_trunc('day',now()) THEN 1 ELSE rl.day_count+1 END,
      day_window=date_trunc('day',now()),updated_at=now()
    RETURNING minute_count,day_count`, [account.id]);
  const quotaRow = quota.rows[0] || {};
  if (Number(quotaRow.minute_count) > 5 || Number(quotaRow.day_count) > 100)
    return send(res, 429, { error: 'xsave_signing_rate_limited', retry_after_seconds: 60 });
  const contentType = String(req.headers['content-type'] || '').toLowerCase();
  if (!contentType.startsWith('application/gzip') && !contentType.startsWith('application/octet-stream'))
    return send(res, 415, { error: 'unsupported_media_type' });
  let packed;
  try { packed = await rawBodyLimit(req, 70 * 1024 * 1024); }
  catch { return send(res, 413, { error: 'xsave_too_large' }); }
  try {
    // This endpoint certifies integrity after signing; structural validation is not anti-cheat
    // validation and must never be used as proof of competitive eligibility.
    inspectCloudSave(packed);
    const root = JSON.parse(gunzipSync(packed, { maxOutputLength: 64 * 1024 * 1024 }).toString('utf8'));
    const signed = signXsaveEnvelope(root, { privateKey: xsaveSigningPrivateKey, keyId: xsaveSigningKeyId });
    const output = gzipSync(Buffer.from(canonicalJson(signed), 'utf8'), { level: 6 });
    res.setHeader('Content-Type', 'application/gzip');
    res.setHeader('Content-Length', String(output.length));
    res.setHeader('Content-Disposition', 'attachment; filename="KeeyX-signed.Xsave"');
    res.setHeader('Cache-Control', 'no-store');
    return res.writeHead(200).end(output);
  } catch (error) {
    return send(res, 400, { error: error?.message || 'xsave_signing_failed' });
  }
}

async function putCloudCareerSave(req, res, slot) {
  const diagnosticsStarted = performance.now();
  const timings = env.CLOUD_SAVE_DIAGNOSTICS === 'true' ? {} : null;
  const recordTiming = (name, started) => {
    if (timings) timings[name] = Number((performance.now() - started).toFixed(2));
  };
  const writeTimingHeader = () => {
    if (!timings) return;
    timings.total = Number((performance.now() - diagnosticsStarted).toFixed(2));
    res.setHeader('Server-Timing', Object.entries(timings)
      .map(([name, duration]) => `${name};dur=${duration}`).join(', '));
  };

  let phaseStarted = performance.now();
  const account = await authenticatedAccount(req);
  recordTiming('auth', phaseStarted);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  if (!validCloudSaveSlot(slot)) return send(res, 400, { error: 'invalid_slot' });
  const expectedRaw = req.headers['x-keeyx-expected-revision'];
  if (typeof expectedRaw !== 'string' || !/^(0|[1-9][0-9]{0,14})$/.test(expectedRaw))
    return send(res, 400, { error: 'expected_revision_required' });
  const expectedRevision = Number(expectedRaw);
  if (!Number.isSafeInteger(expectedRevision)) return send(res, 400, { error: 'expected_revision_invalid' });
  const contentType = String(req.headers['content-type'] || '').toLowerCase();
  if (!contentType.startsWith('application/gzip') && !contentType.startsWith('application/octet-stream'))
    return send(res, 415, { error: 'unsupported_media_type' });

  let payload;
  phaseStarted = performance.now();
  try { payload = await rawBodyLimit(req, 70 * 1024 * 1024); }
  catch {
    writeTimingHeader();
    return send(res, 413, { error: 'cloud_save_too_large' });
  }
  recordTiming('body_read', phaseStarted);

  let inspected;
  phaseStarted = performance.now();
  try {
    inspected = inspectCloudSave(payload, {
      requireSignature: true,
      publicKeys: xsaveSigningPublicKeys,
      ...(timings ? { onTiming: (name, duration) => {
        timings[name] = Number(duration.toFixed(2));
      } } : {})
    });
  } catch (error) {
    recordTiming('inspect_total', phaseStarted);
    writeTimingHeader();
    return send(res, 400, { error: error?.message || 'cloud_save_invalid' });
  }
  recordTiming('inspect_total', phaseStarted);

  // Use the same transaction-level advisory lock key as older replicas, but acquire it
  // inside the write statement to avoid separate lock/unlock database round-trips.
  // Both versions therefore serialize on accountId:slot during a rolling deployment.
  const lockKey = account.id + ':' + slot;
  phaseStarted = performance.now();
  const client = await pool.connect();
  recordTiming('pool_wait', phaseStarted);
  try {
    phaseStarted = performance.now();
    const saved = await client.query(`
      WITH slot_lock AS MATERIALIZED (
        SELECT pg_advisory_xact_lock(hashtextextended($1,0))
      ),
      advanced AS (
        INSERT INTO cloud_career_save_heads(account_id,slot_id,revision)
        SELECT $2,$3::varchar(48),1
        FROM slot_lock
        WHERE $4=0 OR EXISTS (
          SELECT 1 FROM cloud_career_save_heads current_head
          WHERE current_head.account_id=$2 AND current_head.slot_id=$3::varchar(48)
        )
        ON CONFLICT (account_id,slot_id) DO UPDATE
          SET revision=cloud_career_save_heads.revision+1,updated_at=now()
          WHERE cloud_career_save_heads.revision=$4
        RETURNING revision
      )
      INSERT INTO cloud_career_saves(account_id,slot_id,revision,payload,payload_sha256,payload_bytes)
      SELECT $2,$3::varchar(48),advanced.revision,$5,$6,$7
      FROM advanced
      RETURNING revision
    `, [lockKey, account.id, slot, expectedRevision, payload, inspected.sha256, inspected.bytes]);
    recordTiming('db_write', phaseStarted);
    if (!saved.rowCount) {
      // Conflict is an exceptional path; fetch the current revision only when needed.
      phaseStarted = performance.now();
      const latest = await client.query(
        'SELECT revision FROM cloud_career_save_heads WHERE account_id=$1 AND slot_id=$2 LIMIT 1',
        [account.id, slot]
      );
      recordTiming('db_conflict_read', phaseStarted);
      writeTimingHeader();
      return send(res, 409, {
        error: 'cloud_save_revision_conflict',
        current_revision: Number(latest.rows[0]?.revision || 0)
      });
    }
    const nextRevision = Number(saved.rows[0].revision);
    writeTimingHeader();
    return send(res, 200, { saved: true, slot_id: slot, revision: nextRevision, bytes: inspected.bytes, sha256: inspected.sha256 });
  } finally {
    client.release();
  }
}

async function rawBodyLimit(req, maxBytes) {
  const chunks = []; let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > maxBytes) throw new Error('body too large');
    chunks.push(chunk);
  }
  return Buffer.concat(chunks);
}

async function validateCompetitiveSave(req, res) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res, 401, { error: 'unauthorized' });
  const b = await body(req);
  if (!isString(b.roster_version, 64) || !isString(b.roster_sha256, 64) || !/^[0-9a-f]{64}$/.test(b.roster_sha256) || typeof b.player_editor_used !== 'boolean') {
    return send(res, 400, { error: 'invalid_validation_request' });
  }
  const baselineQ = await pool.query(`SELECT roster_version,roster_sha256,active FROM competitive_roster_baselines WHERE roster_version=$1 AND active=true LIMIT 1`, [b.roster_version]);
  const result = evaluateCompetitiveSave({ rosterVersion: b.roster_version, submittedDigest: b.roster_sha256, baseline: baselineQ.rows[0] || null, playerEditorUsed: b.player_editor_used, serverVerifiedRoster: false });
  await pool.query(`INSERT INTO competitive_save_validation_events(account_id,roster_version,submitted_sha256,eligible,reason) VALUES($1,$2,$3,$4,$5)`, [account.id, b.roster_version, b.roster_sha256, result.eligible, result.reason]);
  return send(res, 200, { eligible: result.eligible, reason: result.reason, roster_version: b.roster_version, validated_at: new Date().toISOString() });
}

async function entitlement(req, res) {
  if (!vipPrivateKey) return send(res, 503, { error: 'vip_signing_not_configured' });
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const q = await pool.query('SELECT vip_active,vip_expires_at FROM accounts WHERE id=$1', [account.id]); const row = q.rows[0];
  const active = !!row?.vip_active && Number(row.vip_expires_at) > epoch(); const expiry = Math.max(1, Number(row?.vip_expires_at || 1));
  const payload = `keeyx-vip-v1\n${account.id}\n${active ? 'true' : 'false'}\n${expiry}`;
  const signer = createSign('RSA-SHA256'); signer.update(payload, 'utf8'); signer.end();
  send(res, 200, { account_id: account.id, active, expires_at: expiry, signature: signer.sign(vipPrivateKey, 'base64') });
}
async function sendPushToAccount(accountId, category, title, message, data = {}) {
  if (!firebaseAuth || !env.FIREBASE_PROJECT_ID) return { sent: 0, configured: false };
  const devices = await pool.query(`SELECT token_hash,token FROM push_device_tokens WHERE account_id=$1 AND active=true AND platform='android'`, [accountId]);
  if (!devices.rowCount) return { sent: 0, configured: true };
  try {
    firebaseClientPromise ||= firebaseAuth.getClient();
    const client = await firebaseClientPromise;
    const auth = await client.getAccessToken();
    if (!auth?.token) throw new Error('firebase_access_token_unavailable');
    let sent = 0;
    for (const device of devices.rows) {
      const response = await fetch(`https://fcm.googleapis.com/v1/projects/${encodeURIComponent(env.FIREBASE_PROJECT_ID)}/messages:send`, {
        method: 'POST', headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({ message: { token: device.token, notification: { title: String(title).slice(0, 100), body: String(message).slice(0, 240) }, data: { category: String(category), ...Object.fromEntries(Object.entries(data).map(([k,v]) => [String(k), String(v)])) }, android: { priority: 'HIGH', notification: { channel_id: 'keeyx_online' } } } })
      });
      if (response.ok) sent++;
      else {
        const error = await response.json().catch(() => ({}));
        const code = error?.error?.details?.find(x => x.errorCode)?.errorCode;
        if (response.status === 404 || code === 'UNREGISTERED') {
          await pool.query(`UPDATE push_device_tokens SET active=false,updated_at=now() WHERE token_hash=$1`, [device.token_hash]);
        } else console.error('FCM send failed', response.status, error?.error?.status || 'unknown');
      }
    }
    return { sent, configured: true };
  } catch (error) {
    console.error('FCM dispatch unavailable', error?.message || 'unknown');
    return { sent: 0, configured: true, failed: true };
  }
}

async function registerPushDevice(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const b=await body(req); const token=b.token; const platform=b.platform||'android';
  if(!isString(token,4096) || token.trim().length<40 || !['android'].includes(platform)) return send(res,400,{error:'invalid_push_token'});
  await pool.query(`INSERT INTO push_device_tokens(account_id,token_hash,token,platform,last_seen_at,active)
    VALUES($1,$2,$3,$4,now(),true) ON CONFLICT(token_hash) DO UPDATE SET account_id=EXCLUDED.account_id,token=EXCLUDED.token,platform=EXCLUDED.platform,last_seen_at=now(),active=true`,[account.id,sha(token),token,platform]);
  return send(res,200,{registered:true,platform});
}
async function unregisterPushDevice(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const b=await body(req); const token=b.token;
  if(!isString(token,4096)) return send(res,400,{error:'invalid_push_token'});
  await pool.query(`UPDATE push_device_tokens SET active=false,updated_at=now() WHERE account_id=$1 AND token_hash=$2`,[account.id,sha(token)]);
  return send(res,200,{unregistered:true});
}

async function adminChatReports(req,res) {
  const admin=await requireAdmin(req,res,'auditor'); if(!admin) return;
  const url=new URL(req.url,'http://localhost');
  const status=url.searchParams.get('status') || 'open';
  if(!['open','reviewing','resolved','dismissed','all'].includes(status))
    return send(res,400,{error:'invalid_report_status'});
  const q=await pool.query(`SELECT r.id,r.reason,r.details,r.status,r.created_at,m.id AS message_id,m.room_key,m.body,m.deleted_at,
    'Player-'||upper(substr(replace(m.account_id::text,'-',''),1,6)) AS author_name,
    'Player-'||upper(substr(replace(r.reporter_account_id::text,'-',''),1,6)) AS reporter_name
    FROM global_chat_reports r JOIN global_chat_messages m ON m.id=r.message_id
    WHERE ($1='all' OR r.status=$1) ORDER BY r.created_at ASC LIMIT 100`,[status]);
  await auditAdmin(admin.id,'chat.reports.viewed','global_chat_reports',null,{count:q.rowCount,status});
  return send(res,200,{reports:q.rows});
}

async function reviewAdminChatReport(req,res,reportId) {
  const admin=await requireAdmin(req,res,'operator'); if(!admin) return;
  if(!Number.isSafeInteger(reportId)||reportId<1) return send(res,400,{error:'invalid_report_id'});
  const result=await reviewChatReport(pool,auditAdmin,admin.id,reportId,await body(req));
  return send(res,result.code,result.payload);
}

async function chatMessages(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const url=new URL(req.url,'http://localhost');
  const room=normalizeChatRoom(url.searchParams.get('room') || 'global');
  if(!room) return send(res,400,{error:'invalid_chat_room'});
  const afterRaw=url.searchParams.get('after_id') || '0';
  if(!/^\d{1,15}$/.test(afterRaw)) return send(res,400,{error:'invalid_chat_cursor'});
  const afterId=Number(afterRaw);
  const limit=clampInt(url.searchParams.get('limit'),50,1,100);
  const fields=`m.id,m.account_id AS author_account_id,m.room_key,m.body,m.created_at,
    'Player-'||upper(substr(replace(m.account_id::text,'-',''),1,6)) AS author_name`;
  const visibility=`m.room_key=$1 AND m.deleted_at IS NULL
    AND NOT EXISTS(SELECT 1 FROM global_chat_blocks b WHERE b.account_id=$2 AND b.blocked_account_id=m.account_id)`;
  const q=afterId>0
    ? await pool.query(`SELECT ${fields} FROM global_chat_messages m WHERE ${visibility} AND m.id>$3 ORDER BY m.id ASC LIMIT $4`,[room,account.id,afterId,limit])
    : await pool.query(`SELECT * FROM (SELECT ${fields} FROM global_chat_messages m WHERE ${visibility} ORDER BY m.id DESC LIMIT $3) latest ORDER BY id ASC`,[room,account.id,limit]);
  return send(res,200,{room,messages:q.rows,server_time:new Date().toISOString()});
}

async function chatSend(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const input=await body(req), room=normalizeChatRoom(input.room || 'global'), message=normalizeChatBody(input.body);
  if(!room) return send(res,400,{error:'invalid_chat_room'});
  if(!message) return send(res,400,{error:'invalid_chat_message'});
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    await client.query('SELECT pg_advisory_xact_lock(hashtextextended($1,0))',[account.id]);
    const muted=await client.query(`SELECT expires_at AS muted_until FROM chat_restrictions WHERE account_id=$1
      AND expires_at>now() AND appeal_status IS DISTINCT FROM 'revoked' ORDER BY expires_at DESC LIMIT 1`,[account.id]);
    if(muted.rowCount) { await client.query('ROLLBACK'); return send(res,403,{error:'chat_muted',muted_until:muted.rows[0].muted_until}); }
    const recent=await client.query(`SELECT count(*)::int AS count FROM global_chat_messages
      WHERE account_id=$1 AND created_at>now()-interval '10 seconds'`,[account.id]);
    if(Number(recent.rows[0]?.count||0)>=4) {
      await client.query('ROLLBACK');
      return send(res,429,{error:'chat_rate_limited',retry_after_seconds:10});
    }
    const inserted=await client.query(`INSERT INTO global_chat_messages(account_id,room_key,body)
      VALUES($1,$2,$3) RETURNING id,account_id AS author_account_id,room_key,body,created_at,
      'Player-'||upper(substr(replace(account_id::text,'-',''),1,6)) AS author_name`,[account.id,room,message]);
    await client.query('COMMIT');
    return send(res,201,{message:inserted.rows[0]});
  } catch(error) {
    await client.query('ROLLBACK');
    throw error;
  } finally { client.release(); }
}

async function chatReport(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const input=await body(req), messageId=Number(input.message_id), reason=normalizeChatReport(input.reason);
  const details=typeof input.details==='string'?input.details.trim():'';
  if(!Number.isSafeInteger(messageId)||messageId<1||!reason||details.length>300)
    return send(res,400,{error:'invalid_chat_report'});
  const message=await pool.query('SELECT account_id FROM global_chat_messages WHERE id=$1 AND deleted_at IS NULL',[messageId]);
  if(!message.rowCount) return send(res,404,{error:'message_not_found'});
  if(message.rows[0].account_id===account.id) return send(res,400,{error:'cannot_report_own_message'});
  const reported=await pool.query(`INSERT INTO global_chat_reports(reporter_account_id,message_id,reason,details)
    VALUES($1,$2,$3,$4) ON CONFLICT(reporter_account_id,message_id) DO NOTHING RETURNING id`,
    [account.id,messageId,reason,details]);
  if(!reported.rowCount) return send(res,409,{error:'already_reported'});
  return send(res,201,{reported:true,report_id:reported.rows[0].id});
}

async function chatBlock(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const input=await body(req), target=input.blocked_account_id;
  if(!isChatAccountId(target)||target===account.id) return send(res,400,{error:'invalid_chat_block'});
  await pool.query(`INSERT INTO global_chat_blocks(account_id,blocked_account_id)
    VALUES($1,$2) ON CONFLICT(account_id,blocked_account_id) DO NOTHING`,[account.id,target]);
  return send(res,200,{blocked:true});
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
function otpDigest(id,email,code){return createHmac('sha256',otpHmacSecret).update(`${id}\n${email}\n${code}`).digest('hex');}
function setHeaders(res){res.setHeader('Content-Type','application/json; charset=utf-8');res.setHeader('Cache-Control','no-store');res.setHeader('X-Content-Type-Options','nosniff');res.setHeader('Referrer-Policy','no-referrer');res.setHeader('Vary','Origin');}
function send(res,status,obj){res.writeHead(status).end(JSON.stringify(obj));}
async function rawBody(req){const chunks=[];let size=0;for await(const chunk of req){size+=chunk.length;if(size>20000)throw new Error('body too large');chunks.push(chunk);}return Buffer.concat(chunks);}
async function body(req){const raw=await rawBody(req);try{return JSON.parse(raw.toString('utf8')||'{}');}catch{return {};}}
function bearer(req){const h=req.headers.authorization||'';return h.startsWith('Bearer ')?h.slice(7):null;}
function randomToken(){return randomBytes(32).toString('base64url');}

function randomInt(min,max){return randomBytes(4).readUInt32BE(0)%(max-min)+min;}
function sha(v){return createHash('sha256').update(v).digest('hex');}
function epoch(){return Math.floor(Date.now()/1000);}
function isString(v,max){return typeof v==='string'&&v.length>0&&v.length<=max&&!/[\r\n]/.test(v);}
function validEmail(v){return v.length<=254&&/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v);}
function clampInt(v,def,min,max){const n=Number(v??def);return Number.isInteger(n)&&n>=min&&n<=max?n:def;}
process.on('SIGTERM',()=>{server.close(()=>pool.end().finally(()=>process.exit(0)));});

// ---------------------------------------------------------------- laga online + rank pemain
function onlineMatchView(m, accountId) {
  const iAmHome = m.home_account === accountId;
  const view = { id: m.id, i_am_home: iAmHome, home: m.home_team, away: m.away_team, live: !!m.live };
  if (m.live && m.started_at) { view.started_ms = new Date(m.started_at).getTime(); view.server_ms = Date.now(); view.seconds_per_minute = liveSecPerMin; }
  return view;
}
async function onlineQueueJoin(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const input = await body(req), live = input.live === true, c = await pool.connect();
  try {
    await c.query('BEGIN');
    const memberQ=await c.query(`SELECT m.account_id,m.club_name,m.roster_snapshot FROM online_league_members m
      JOIN online_league_seasons s ON s.id=m.season_id JOIN online_leagues l ON l.id=s.league_id
      WHERE m.account_id=$1 AND s.status IN ('forming','active') AND l.is_system=true
      ORDER BY s.created_at DESC LIMIT 1 FOR SHARE OF m,s`,[account.id]);
    const profileQ=await c.query(`SELECT account_id,club_name,roster_snapshot FROM all_rank_profiles WHERE account_id=$1 FOR SHARE`,[account.id]);
    const mode=input.mode==='all_rank'||!memberQ.rowCount?'all_rank':'league';
    const source=mode==='league'?memberQ:profileQ;
    if(!source.rowCount) { await c.query('ROLLBACK'); return send(res,403,{error:mode==='league'?'official_online_roster_required':'all_rank_profile_required'}); }
    const canonical=buildCanonicalOnlineMatchTeam(input.team,source.rows[0]);
    if(!canonical.eligible) { await c.query('ROLLBACK'); return send(res,400,{error:canonical.reason}); }
    const team=sanitizeTeam(canonical.team);
    if(!team || team.xi.length!==11 || team.bench.length!==13) { await c.query('ROLLBACK'); return send(res,400,{error:'official_team_invalid'}); }
    await c.query(`DELETE FROM online_queue WHERE last_seen_at < now() - interval '45 seconds' OR account_id=$1`,[account.id]);
    const opp=await c.query(`SELECT q.account_id,q.team FROM online_queue q
      WHERE q.account_id<>$1 AND q.live=$2 AND q.queue_mode=$3
        AND (SELECT count(*) FROM online_matches pm WHERE pm.status<>'void' AND pm.created_at>now()-interval '24 hours'
          AND ((pm.home_account=$1 AND pm.away_account=q.account_id) OR (pm.home_account=q.account_id AND pm.away_account=$1)))<3
      ORDER BY q.created_at LIMIT 1 FOR UPDATE SKIP LOCKED`,[account.id,live,mode]);
    if(!opp.rows[0]) {
      await c.query(`INSERT INTO online_queue(account_id,team,live,queue_mode) VALUES($1,$2,$3,$4)`,[account.id,team,live,mode]);
      await c.query('COMMIT'); return send(res,200,{status:'waiting'});
    }
    const opponentProfile=mode==='league'
      ? await c.query(`SELECT m.account_id,m.club_name,m.roster_snapshot FROM online_league_members m
          JOIN online_league_seasons s ON s.id=m.season_id JOIN online_leagues l ON l.id=s.league_id
          WHERE m.account_id=$1 AND s.status IN ('forming','active') AND l.is_system=true
          ORDER BY s.created_at DESC LIMIT 1 FOR SHARE OF m,s`,[opp.rows[0].account_id])
      : await c.query(`SELECT account_id,club_name,roster_snapshot FROM all_rank_profiles WHERE account_id=$1 FOR SHARE`,[opp.rows[0].account_id]);
    const opponentCanonical=opponentProfile.rowCount
      ? buildCanonicalOnlineMatchTeam(opp.rows[0].team,opponentProfile.rows[0]) : {eligible:false};
    const opponentTeam=opponentCanonical.eligible?sanitizeTeam(opponentCanonical.team):null;
    if(!opponentTeam || opponentTeam.xi.length!==11 || opponentTeam.bench.length!==13) {
      await c.query(`DELETE FROM online_queue WHERE account_id=$1`,[opp.rows[0].account_id]);
      await c.query(`INSERT INTO online_queue(account_id,team,live,queue_mode) VALUES($1,$2,$3,$4)`,[account.id,team,live,mode]);
      await c.query('COMMIT'); return send(res,200,{status:'waiting'});
    }
    const home={...opponentTeam,nonce:newNonce(Math.random)},away={...team,nonce:newNonce(Math.random)};
    await c.query(`DELETE FROM online_queue WHERE account_id=$1`,[opp.rows[0].account_id]);
    const ins=await c.query(`INSERT INTO online_matches(home_account,away_account,home_team,away_team,away_seen,live,started_at,home_stake_gm,away_stake_gm,all_rank_stake_settlement,all_rank_points_only)
      VALUES($1,$2,$3,$4,true,$5,CASE WHEN $5 THEN now()+make_interval(secs=>$6) END,$7,$7,FALSE,$8)
      RETURNING id,home_account,away_account,home_team,away_team,live,started_at,home_stake_gm,away_stake_gm,all_rank_stake_settlement,all_rank_points_only`,
      [opp.rows[0].account_id,account.id,home,away,live,liveCountdownSec,MATCH_ENTRY_FEE_GM,mode === 'all_rank']);
    // Only league-mode queue matches may consume scheduled league fixtures.
    // All Rank remains independent even when both accounts also hold league memberships.
    let scheduledFixture = { rowCount: 0, rows: [] };
    if (mode === 'league') {
      await c.query(`UPDATE online_league_fixtures SET match_id=$3,status='pending'
        WHERE status='scheduled' AND scheduled_at<=now() AND ((home_account=$1 AND away_account=$2) OR (home_account=$2 AND away_account=$1))`,
        [ins.rows[0].home_account,ins.rows[0].away_account,ins.rows[0].id]);
      scheduledFixture = await c.query(`SELECT id FROM online_league_fixtures WHERE match_id=$1 AND status='pending' LIMIT 1`,[ins.rows[0].id]);
    }
    if(!scheduledFixture.rowCount && mode === 'league') {
      const homeStake=await debitGm(c,{accountId:ins.rows[0].home_account,amount:Number(ins.rows[0].home_stake_gm),
        idempotencyKey:`online-match-entry:${ins.rows[0].id}`,description:'Biaya pertandingan online',
        referenceType:'online_match',referenceId:ins.rows[0].id});
      if(homeStake.error) { await c.query('ROLLBACK'); return send(res,402,{error:homeStake.error,reason:'insufficient_entry_fee',side:ins.rows[0].home_account===account.id?'self':'opponent',required:Number(ins.rows[0].home_stake_gm)}); }
      const awayStake=await debitGm(c,{accountId:ins.rows[0].away_account,amount:Number(ins.rows[0].away_stake_gm),
        idempotencyKey:`online-match-entry:${ins.rows[0].id}`,description:'Biaya pertandingan online',
        referenceType:'online_match',referenceId:ins.rows[0].id});
      if(awayStake.error) { await c.query('ROLLBACK'); return send(res,402,{error:awayStake.error,reason:'insufficient_entry_fee',side:ins.rows[0].away_account===account.id?'self':'opponent',required:Number(ins.rows[0].away_stake_gm)}); }
    }
    await c.query('COMMIT');
    return send(res,200,{status:'matched',match:onlineMatchView(ins.rows[0],account.id)});
  } catch(e) { await c.query('ROLLBACK').catch(()=>{}); throw e; } finally { c.release(); }
}
async function onlineQueuePoll(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const m = await pool.query(`UPDATE online_matches SET home_seen=true WHERE id=(SELECT id FROM online_matches WHERE home_account=$1 AND home_seen=false AND status='pending' AND created_at > now() - interval '2 minutes' ORDER BY created_at DESC LIMIT 1) RETURNING id,home_account,away_account,home_team,away_team,live,started_at`, [account.id]);
  if (m.rows[0]) return send(res, 200, { status: 'matched', match: onlineMatchView(m.rows[0], account.id) });
  // Refresh liveness at most once every 10 seconds; preserve created_at as FIFO order.
  await pool.query(`UPDATE online_queue SET last_seen_at=now()
    WHERE account_id=$1 AND last_seen_at < now() - interval '10 seconds'`, [account.id]);
  send(res, 200, { status: 'waiting' });
}
async function onlineQueueLeave(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  await pool.query(`DELETE FROM online_queue WHERE account_id=$1`, [account.id]);
  send(res, 200, { status: 'left' });
}
async function onlineMatchResult(req, res, id) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const input = await body(req);
  const c = await pool.connect();
  try {
    await c.query('BEGIN');
    const q = await c.query(`SELECT * FROM online_matches WHERE id=$1 FOR UPDATE`, [id]);
    const m = q.rows[0];
    if (!m || (m.home_account !== account.id && m.away_account !== account.id)) { await c.query('ROLLBACK'); return send(res, 404, { error: 'match_not_found' }); }
    if (m.status !== 'pending') {
      if (m.status === 'done' && onlineMatchSigningKey) {
        const saved = await c.query(`SELECT engine_version,seed,home_score,away_score,goals,result_sha256,
          payload_canonical,signature_algorithm,signature_key_id,signature_base64
          FROM online_match_results WHERE match_id=$1`, [id]);
        const row = saved.rows[0];
        if (row && row.signature_algorithm === 'HMAC-SHA256' &&
            verifyOnlineMatchAttestation({
              payloadCanonical: row.payload_canonical,
              signatureBase64: row.signature_base64,
              resultSha256: row.result_sha256
            }, onlineResultHmacKeyring.get(row.signature_key_id), row.signature_key_id)) {
          const receipt = {
            verified: true,
            engine_version: row.engine_version,
            seed: row.seed,
            home_score: Number(row.home_score),
            away_score: Number(row.away_score),
            goals: row.goals,
            result_sha256: row.result_sha256,
            signature_algorithm: row.signature_algorithm,
            signature_key_id: row.signature_key_id
          };
          await c.query('COMMIT');
          return send(res, 200, {
            status: 'done',
            server_result: receipt,
            ...(m.live ? { live_result: receipt } : {})
          });
        }
      }
      await c.query('COMMIT');
      return send(res, 200, { status: m.status });
    }
    if (m.live && liveMinute(new Date(m.started_at).getTime(), Date.now(), liveSecPerMin) < 90) { await c.query('ROLLBACK'); return send(res, 409, { error: 'match_not_finished' }); }
    let report, liveSimulation = null, liveEventRows = null, resultAttestation = null;
    if (m.live) {
      if (!onlineMatchSigningKey) {
        await c.query('ROLLBACK');
        return send(res, 503, { error: 'online_result_signing_not_configured' });
      }
      const eventQ = await c.query(
        `SELECT id,minute,side,kind,payload FROM online_live_events WHERE match_id=$1 ORDER BY id`,
        [id]
      );
      liveEventRows = eventQ.rows;
      try {
        liveSimulation = simulateOnlineLiveMatch(m, liveEventRows);
        report = normalizeMatchReport(m, { goals: liveSimulation.goals, cards: [], saves: [] });
        if (!report) throw new Error('server_generated_report_invalid');
        resultAttestation = createOnlineMatchAttestation({
          matchId: id,
          match: m,
          eventRows: liveEventRows,
          result: liveSimulation,
          signingKey: onlineMatchSigningKey,
          signingKeyId: onlineMatchSigningKeyId
        });
      } catch (error) {
        console.warn('online_live_result_rejected', { match_id: id, reason: error?.message || 'invalid_live_result' });
        await c.query('ROLLBACK');
        return send(res, 409, { error: 'live_result_verification_failed' });
      }
    } else {
      if (!onlineMatchSigningKey) {
        await c.query('ROLLBACK');
        return send(res, 503, { error: 'online_result_signing_not_configured' });
      }
      try {
        // Non-Live matchmaking uses the exact neutral-profile LocalMatch/MatchEngine model.
        // The server-owned team snapshots and nonce seed are the only simulation inputs;
        // the submitted goals/cards/saves payload is deliberately ignored.
        liveSimulation = simulateOnlineMatch(m);
        report = normalizeMatchReport(m, { goals: liveSimulation.goals, cards: [], saves: [] });
        if (!report) throw new Error('server_generated_report_invalid');
        resultAttestation = createOnlineMatchAttestation({
          matchId: id,
          match: m,
          eventRows: [],
          result: liveSimulation,
          signingKey: onlineMatchSigningKey,
          signingKeyId: onlineMatchSigningKeyId
        });
      } catch (error) {
        console.warn('online_match_result_rejected', { match_id: id, reason: error?.message || 'invalid_server_match_result' });
        await c.query('ROLLBACK');
        return send(res, 409, { error: 'server_match_result_verification_failed' });
      }
    }
    const fixtureQ=await c.query(`SELECT id,season_id,home_account,away_account FROM online_league_fixtures WHERE match_id=$1 AND status='pending' FOR UPDATE`,[id]);
    if (resultAttestation) {
      await c.query(`INSERT INTO online_match_results
        (match_id,protocol_version,engine_version,seed,home_score,away_score,goals,
         team_snapshot_sha256,event_log_sha256,payload_canonical,result_sha256,
         signature_algorithm,signature_key_id,signature_base64)
        VALUES($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14)`,
        [id,resultAttestation.protocolVersion,resultAttestation.engineVersion,resultAttestation.seed,
         resultAttestation.homeScore,resultAttestation.awayScore,JSON.stringify(resultAttestation.goals),
         resultAttestation.teamSnapshotSha256,resultAttestation.eventLogSha256,
         resultAttestation.payloadCanonical,resultAttestation.resultSha256,
         resultAttestation.signatureAlgorithm,resultAttestation.signatureKeyId,resultAttestation.signatureBase64]);
    }
    for (const r of statRows(m, report)) {
      await c.query(`INSERT INTO online_player_stats(player_key,name,club,goals,assists,matches,rating_sum,appearances,clean_sheets,yellow_cards,red_cards,saves) VALUES($1,$2,$3,$4,$5,1,$6,$7,$8,$9,$10,$11)
        ON CONFLICT (player_key) DO UPDATE SET name=EXCLUDED.name, club=EXCLUDED.club, goals=online_player_stats.goals+EXCLUDED.goals, assists=online_player_stats.assists+EXCLUDED.assists, matches=online_player_stats.matches+1, appearances=online_player_stats.appearances+EXCLUDED.appearances, clean_sheets=online_player_stats.clean_sheets+EXCLUDED.clean_sheets, yellow_cards=online_player_stats.yellow_cards+EXCLUDED.yellow_cards, red_cards=online_player_stats.red_cards+EXCLUDED.red_cards, saves=online_player_stats.saves+EXCLUDED.saves, rating_sum=online_player_stats.rating_sum+EXCLUDED.rating_sum, updated_at=now()`,
        [r.key, r.name, r.club, r.goals, r.assists, r.rating.toFixed(2), r.appearances, r.clean_sheets, r.yellow_cards, r.red_cards, r.saves]);
      if (fixtureQ.rowCount) {
        await c.query(`INSERT INTO online_player_season_stats(season_id,division,player_key,name,club,goals,assists,matches,rating_sum,appearances,clean_sheets,yellow_cards,red_cards,saves)
          SELECT $1,l.division,$2,$3,$4,$5,$6,1,$7,$8,$9,$10,$11,$12 FROM online_league_seasons s JOIN online_leagues l ON l.id=s.league_id WHERE s.id=$1
          ON CONFLICT (season_id,player_key) DO UPDATE SET name=EXCLUDED.name,club=EXCLUDED.club,goals=online_player_season_stats.goals+EXCLUDED.goals,
          assists=online_player_season_stats.assists+EXCLUDED.assists,matches=online_player_season_stats.matches+1,
          appearances=online_player_season_stats.appearances+EXCLUDED.appearances,clean_sheets=online_player_season_stats.clean_sheets+EXCLUDED.clean_sheets,yellow_cards=online_player_season_stats.yellow_cards+EXCLUDED.yellow_cards,red_cards=online_player_season_stats.red_cards+EXCLUDED.red_cards,saves=online_player_season_stats.saves+EXCLUDED.saves,rating_sum=online_player_season_stats.rating_sum+EXCLUDED.rating_sum,updated_at=now()`,
          [fixtureQ.rows[0].season_id,r.key,r.name,r.club,r.goals,r.assists,r.rating.toFixed(2),r.appearances,r.clean_sheets,r.yellow_cards,r.red_cards,r.saves]);
      }
    }
    const score=[0,0]; for (const goal of report.goals) score[goal.s]++;
    if (!fixtureQ.rowCount) {
      if (!m.all_rank_points_only) {
        const rewards = matchRewardsForScore(score[0], score[1]);
        if (rewards.homeReward > 0) await creditGm(c, {
          accountId: m.home_account, amount: rewards.homeReward, entryType: 'reward',
          idempotencyKey: `online-match-reward:${id}`,
          description: 'Hadiah kemenangan matchmaking online',
          referenceType: 'online_match', referenceId: id
        });
        if (rewards.awayReward > 0) await creditGm(c, {
          accountId: m.away_account, amount: rewards.awayReward, entryType: 'reward',
          idempotencyKey: `online-match-reward:${id}`,
          description: 'Hadiah kemenangan matchmaking online',
          referenceType: 'online_match', referenceId: id
        });
      }
      if (m.all_rank_points_only) {
        // All Rank is a separate global monthly table; scheduled league fixtures never enter it.
        // Club names are copied from the server-canonicalized team snapshot at queue time.
        // A later profile change cannot rewrite the identity of an already played match.
        const clubByAccount = new Map([
          [m.home_account, String(m.home_team?.club || '').trim()],
          [m.away_account, String(m.away_team?.club || '').trim()]
        ]);
        if ([...clubByAccount.values()].some(name => !name || name.length > 40)) throw new Error('all_rank_official_club_missing');
        const periodQ = await c.query(`SELECT date_trunc('month', now() AT TIME ZONE 'Asia/Jakarta')::date AS period_start`);
        const periodStart = periodQ.rows[0].period_start;
        const outcomes = [
          { account:m.home_account, club:clubByAccount.get(m.home_account), gf:score[0], ga:score[1] },
          { account:m.away_account, club:clubByAccount.get(m.away_account), gf:score[1], ga:score[0] }
        ];
        const matchInsert = await c.query(`INSERT INTO all_rank_monthly_matches
          (match_id,period_start,home_account,away_account,home_score,away_score)
          VALUES($1,$2,$3,$4,$5,$6) ON CONFLICT(match_id) DO NOTHING RETURNING match_id`,
          [id,periodStart,m.home_account,m.away_account,score[0],score[1]]);
        if (matchInsert.rowCount) {
          for (const side of outcomes) {
            const points = side.gf > side.ga ? 3 : side.gf === side.ga ? 1 : 0;
            await c.query(`INSERT INTO all_rank_monthly_standings
              (period_start,account_id,club_name,played,won,drawn,lost,goals_for,goals_against,points)
              VALUES($1,$2,$3,1,$4,$5,$6,$7,$8,$9)
              ON CONFLICT(period_start,account_id) DO UPDATE SET
                club_name=EXCLUDED.club_name,played=all_rank_monthly_standings.played+1,
                won=all_rank_monthly_standings.won+EXCLUDED.won,
                drawn=all_rank_monthly_standings.drawn+EXCLUDED.drawn,
                lost=all_rank_monthly_standings.lost+EXCLUDED.lost,
                goals_for=all_rank_monthly_standings.goals_for+EXCLUDED.goals_for,
                goals_against=all_rank_monthly_standings.goals_against+EXCLUDED.goals_against,
                points=all_rank_monthly_standings.points+EXCLUDED.points,updated_at=now()`,
              [periodStart,side.account,side.club,side.gf>side.ga?1:0,side.gf===side.ga?1:0,side.gf<side.ga?1:0,side.gf,side.ga,points]);
          }
        }
      }
    }
    if (fixtureQ.rowCount) {
      const fixture=fixtureQ.rows[0];
      const homeScore=fixture.home_account===m.home_account?score[0]:score[1];
      const awayScore=fixture.away_account===m.away_account?score[1]:score[0];
      await c.query(`UPDATE online_league_fixtures SET status='played',home_score=$2,away_score=$3,played_at=now() WHERE id=$1`,
        [fixture.id,homeScore,awayScore]);
      const sides=[
        {account:fixture.home_account,gf:homeScore,ga:awayScore},
        {account:fixture.away_account,gf:awayScore,ga:homeScore}
      ];
      for (const side of sides) {
        const won=side.gf>side.ga, drawn=side.gf===side.ga, lost=side.gf<side.ga;
        await c.query(`UPDATE online_league_standings SET played=played+1,won=won+$3,drawn=drawn+$4,lost=lost+$5,
          goals_for=goals_for+$6,goals_against=goals_against+$7,points=points+$8,updated_at=now()
          WHERE season_id=$1 AND account_id=$2`,
          [fixture.season_id,side.account,won?1:0,drawn?1:0,lost?1:0,side.gf,side.ga,won?3:drawn?1:0]);
      }
    }
    await c.query(`UPDATE online_matches SET status='done' WHERE id=$1`, [id]);
    if (fixtureQ.rowCount) await finalizeOnlineLeagueSeason(c, fixtureQ.rows[0].season_id);
    await c.query('COMMIT');
    if (fixtureQ.rowCount) { const scoreText = `${score[0]}-${score[1]}`; void sendPushToAccount(m.home_account,'MATCH','Hasil pertandingan tersedia',`Pertandingan Liga Online selesai (${scoreText}).`,{match_id:id,season_id:fixtureQ.rows[0].season_id}); void sendPushToAccount(m.away_account,'MATCH','Hasil pertandingan tersedia',`Pertandingan Liga Online selesai (${scoreText}).`,{match_id:id,season_id:fixtureQ.rows[0].season_id}); }
    const response = { status: 'done', league_fixture_updated: fixtureQ.rowCount>0 };
    if (resultAttestation) {
      const receipt = {
        verified: true,
        engine_version: resultAttestation.engineVersion,
        seed: resultAttestation.seed,
        home_score: resultAttestation.homeScore,
        away_score: resultAttestation.awayScore,
        goals: resultAttestation.goals,
        result_sha256: resultAttestation.resultSha256,
        signature_algorithm: resultAttestation.signatureAlgorithm,
        signature_key_id: resultAttestation.signatureKeyId
      };
      response.server_result = receipt;
      if (m.live) response.live_result = receipt;
    }
    send(res, 200, response);
  } catch (e) { await c.query('ROLLBACK').catch(() => {}); throw e; } finally { c.release(); }
}

async function allRankLeaderboard(req,res) {
  const account = await authenticatedAccount(req);
  if (!account) return send(res,401,{error:'unauthorized'});
  const params = new URL(req.url,'http://localhost').searchParams;
  const requested = params.get('month') || '';
  if (requested && !/^\d{4}-(0[1-9]|1[0-2])$/.test(requested))
    return send(res,400,{error:'invalid_month'});

  // Resolve period, top 100, current account rank and reset date in one DB round-trip.
  const query = [
    "WITH period AS (",
    "  SELECT CASE WHEN $1='' THEN date_trunc('month',now() AT TIME ZONE 'Asia/Jakarta')::date",
    "    ELSE to_date($1 || '-01','YYYY-MM-DD') END AS period_start",
    "), top_rows AS (",
    "  SELECT ROW_NUMBER() OVER(ORDER BY points DESC,(goals_for-goals_against) DESC,",
    "      goals_for DESC,won DESC,club_name ASC,account_id ASC)::int AS rank,",
    "    ranked.account_id,ranked.club_name,ranked.played,ranked.won,ranked.drawn,ranked.lost,",
    "    ranked.goals_for,ranked.goals_against,(ranked.goals_for-ranked.goals_against)::int AS goal_difference,",
    "    ranked.points",
    "  FROM (",
    "    SELECT s.account_id,s.club_name,s.played,s.won,s.drawn,s.lost,s.goals_for,s.goals_against,s.points",
    "    FROM all_rank_monthly_standings s",
    "    WHERE s.period_start=(SELECT period_start FROM period)",
    "    ORDER BY s.points DESC,(s.goals_for-s.goals_against) DESC,",
    "      s.goals_for DESC,s.won DESC,s.club_name ASC,s.account_id ASC",
    "    LIMIT 100",
    "  ) ranked",
    "), mine AS (",
    "  SELECT (1 + (",
    "    SELECT COUNT(*) FROM all_rank_monthly_standings ahead",
    "    WHERE ahead.period_start=me.period_start",
    "      AND ROW(-ahead.points,ahead.goals_against-ahead.goals_for,-ahead.goals_for,-ahead.won,ahead.club_name,ahead.account_id)",
    "        < ROW(-me.points,me.goals_against-me.goals_for,-me.goals_for,-me.won,me.club_name,me.account_id)",
    "  ))::int AS rank,",
    "    me.account_id,me.club_name,me.played,me.won,me.drawn,me.lost,",
    "    me.goals_for,me.goals_against,(me.goals_for-me.goals_against)::int AS goal_difference,me.points",
    "  FROM all_rank_monthly_standings me",
    "  JOIN period p ON p.period_start=me.period_start",
    "  WHERE me.account_id=$2",
    "), reset AS (",
    "  SELECT ((date_trunc('month',p.period_start::timestamp) + interval '1 month')",
    "    AT TIME ZONE 'Asia/Jakarta') AS next_reset_at",
    "  FROM period p",
    ")",
    "SELECT p.period_start,reset.next_reset_at,",
    "  COALESCE((SELECT json_agg(json_build_object(",
    "    'rank',t.rank,'account_id',t.account_id,'club_name',t.club_name,",
    "    'played',t.played,'won',t.won,'drawn',t.drawn,'lost',t.lost,",
    "    'goals_for',t.goals_for,'goals_against',t.goals_against,",
    "    'goal_difference',t.goal_difference,'points',t.points,'is_me',t.account_id=$2",
    "  ) ORDER BY t.rank) FROM top_rows t),'[]'::json) AS leaderboard,",
    "  (SELECT json_build_object(",
    "    'rank',m.rank,'account_id',m.account_id,'club_name',m.club_name,",
    "    'played',m.played,'won',m.won,'drawn',m.drawn,'lost',m.lost,",
    "    'goals_for',m.goals_for,'goals_against',m.goals_against,",
    "    'goal_difference',m.goal_difference,'points',m.points",
    "  ) FROM mine m) AS me",
    "FROM period p CROSS JOIN reset"
  ].join('\n');
  const result = await pool.query(query,[requested,account.id]);
  const row = result.rows[0];
  return send(res,200,{
    period:String(row.period_start).slice(0,7),
    timezone:'Asia/Jakarta',
    next_reset_at:row.next_reset_at,
    points_policy:{win:3,draw:1,loss:0},
    leaderboard:row.leaderboard || [],
    me:row.me || null
  });
}
async function onlineRankSeasons(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const params=new URL(req.url,'http://localhost').searchParams;
  const raw=params.get('division')||''; const division=raw===''?null:Number(raw);
  if(division!==null&&(!Number.isInteger(division)||division<1||division>10)) return send(res,400,{error:'invalid_division'});
  const q=await pool.query(`SELECT DISTINCT s.id AS season_id,s.season_no,l.division,l.name AS league_name,s.status AS season_status,s.starts_at,s.ends_at
    FROM online_league_members mine
    JOIN online_league_seasons s ON s.id=mine.season_id
    JOIN online_leagues l ON l.id=s.league_id
    JOIN online_player_season_stats ps ON ps.season_id=s.id AND ps.division=l.division
    WHERE mine.account_id=$1 AND ($2::int IS NULL OR l.division=$2)
    ORDER BY s.season_no DESC,l.division ASC,s.starts_at DESC NULLS LAST,s.id`,[account.id,division]);
  return send(res,200,{seasons:q.rows});
}

async function onlinePlayerProfile(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const key = new URL(req.url, 'http://localhost').searchParams.get('key') || '';
  if (!key || key.length > 180 || /[\u0000-\u001f]/.test(key)) return send(res, 400, { error: 'invalid_player_key' });
  const q = await pool.query(`SELECT player_key,name,club,goals,assists,matches,appearances,clean_sheets,yellow_cards,red_cards,saves,ROUND(rating_sum/matches,1) AS rating FROM online_player_stats WHERE player_key=$1 AND matches>0 LIMIT 1`, [key]);
  if (!q.rowCount) return send(res, 404, { error: 'player_not_found' });
  const r = q.rows[0];
  const history = await pool.query(`SELECT ps.club,ps.season_id,s.season_no,l.division,ps.goals,ps.assists,ps.matches,ps.appearances,ps.clean_sheets,ps.yellow_cards,ps.red_cards,ps.saves,
      ROUND(ps.rating_sum/NULLIF(ps.matches,0),1) AS rating
    FROM online_player_season_stats ps JOIN online_league_seasons s ON s.id=ps.season_id
    JOIN online_leagues l ON l.id=s.league_id WHERE ps.player_key=$1
    ORDER BY s.season_no DESC,l.division ASC,s.starts_at DESC NULLS LAST LIMIT 30`,[key]);
  send(res, 200, { player: { key:r.player_key, name:r.name, club:r.club, goals:r.goals, assists:r.assists, matches:r.matches, appearances:r.appearances, clean_sheets:r.clean_sheets, yellow_cards:r.yellow_cards, red_cards:r.red_cards, saves:r.saves, rating:Number(r.rating), goals_per_match:Number((r.goals/r.matches).toFixed(2)), assists_per_match:Number((r.assists/r.matches).toFixed(2)), club_history:history.rows.map(x=>({...x,rating:Number(x.rating)})) } });
}

async function onlineClubProfile(req,res) {
  const account=await authenticatedAccount(req); if(!account) return send(res,401,{error:'unauthorized'});
  const params=new URL(req.url,'http://localhost').searchParams;
  const club=(params.get('name')||'').trim().slice(0,80);
  const divisionRaw=params.get('division')||'',seasonId=params.get('season_id')||'';
  const division=divisionRaw===''?null:Number(divisionRaw);
  if(!club) return send(res,400,{error:'invalid_club_name'});
  if(division!==null&&(!Number.isInteger(division)||division<1||division>10)) return send(res,400,{error:'invalid_division'});
  if(seasonId&&!/^[0-9a-fA-F-]{36}$/.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const q=await pool.query(`SELECT club,SUM(goals)::int AS goals,SUM(assists)::int AS assists,SUM(matches)::int AS player_appearances,
      ROUND(SUM(rating_sum)/NULLIF(SUM(matches),0),1) AS avg_rating,COUNT(DISTINCT player_key)::int AS players
    FROM online_player_season_stats WHERE lower(club)=lower($1) AND ($2::int IS NULL OR division=$2)
      AND ($3='' OR season_id=$3::uuid) GROUP BY club`,[club,division,seasonId]);
  if(!q.rowCount) return send(res,404,{error:'club_stats_not_found'});
  const players=await pool.query(`SELECT player_key AS key,name,goals,assists,matches,ROUND(rating_sum/NULLIF(matches,0),1) AS rating
    FROM online_player_season_stats WHERE lower(club)=lower($1) AND ($2::int IS NULL OR division=$2)
      AND ($3='' OR season_id=$3::uuid) ORDER BY goals DESC,assists DESC,matches DESC LIMIT 20`,[club,division,seasonId]);
  return send(res,200,{club:q.rows[0],division,season_id:seasonId||null,top_players:players.rows.map(x=>({...x,rating:Number(x.rating)}))});
}

async function onlineRank(req, res) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const sort = new URL(req.url, 'http://localhost').searchParams.get('sort') || 'goals';
  const baseOrder = RANK_SORTS[sort]; if (!baseOrder) return send(res, 400, { error: 'invalid_sort' });
  const params = new URL(req.url, 'http://localhost').searchParams;
  const term = (params.get('q') || '').trim().slice(0, 60);
  const divisionRaw=params.get('division')||'', seasonId=params.get('season_id')||'';
  const division=divisionRaw===''?null:Number(divisionRaw);
  if (division!==null && (!Number.isInteger(division)||division<1||division>10)) return send(res,400,{error:'invalid_division'});
  if (seasonId && !/^[0-9a-fA-F-]{36}$/.test(seasonId)) return send(res,400,{error:'invalid_season_id'});
  const order = sort === 'rating' && (division !== null || seasonId) ? 'rating DESC, matches DESC, goals DESC' : baseOrder;
  let q;
  if (division!==null || seasonId) {
    q=await pool.query(`SELECT player_key,name,club,SUM(goals)::int AS goals,SUM(assists)::int AS assists,SUM(matches)::int AS matches,
      SUM(appearances)::int AS appearances,SUM(clean_sheets)::int AS clean_sheets,
      SUM(yellow_cards)::int AS yellow_cards,SUM(red_cards)::int AS red_cards,SUM(saves)::int AS saves,
      ROUND(SUM(rating_sum)/NULLIF(SUM(matches),0),1) AS rating FROM online_player_season_stats
      WHERE ($1::int IS NULL OR division=$1) AND ($2='' OR season_id=$2::uuid) AND ($3='' OR name ILIKE $4 OR club ILIKE $4)
      GROUP BY player_key,name,club HAVING SUM(matches)>0 ORDER BY ${order} LIMIT 50`,[division,seasonId,term,`%${term}%`]);
  } else {
    q=await pool.query(`SELECT player_key,name,club,goals,assists,matches,appearances,clean_sheets,yellow_cards,red_cards,saves,
      ROUND(rating_sum/NULLIF(matches,0),1) AS rating FROM online_player_stats WHERE matches>0 AND ($1='' OR name ILIKE $2 OR club ILIKE $2) ORDER BY ${order} LIMIT 50`, [term, `%${term}%`]);
  }
  send(res, 200, { sort, query: term, division, season_id:seasonId||null, players: q.rows.map(r => ({
    key:r.player_key,name:r.name,club:r.club,goals:Number(r.goals),assists:Number(r.assists),matches:Number(r.matches),
    appearances:Number(r.appearances||0),clean_sheets:Number(r.clean_sheets||0),yellow_cards:Number(r.yellow_cards||0),
    red_cards:Number(r.red_cards||0),saves:Number(r.saves||0),rating:Number(r.rating)
  })) });
}

async function liveMatchFor(accountId, id) {
  const q = await pool.query(`SELECT * FROM online_matches WHERE id=$1 AND live=true`, [id]);
  const m = q.rows[0];
  if (!m || (m.home_account !== accountId && m.away_account !== accountId)) return null;
  return m;
}
async function onlineLiveState(req, res, id, since) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const m = await liveMatchFor(account.id, id); if (!m) return send(res, 404, { error: 'match_not_found' });
  const startedMs = new Date(m.started_at).getTime(), nowMs = Date.now(), minute = liveMinute(startedMs, nowMs, liveSecPerMin);
  const ev = await pool.query(`SELECT id,minute,side,kind,payload FROM online_live_events WHERE match_id=$1 AND id>$2 ORDER BY id LIMIT 200`, [id, since]);
  send(res, 200, { server_ms: nowMs, started_ms: startedMs, seconds_per_minute: liveSecPerMin, minute, finished: minute >= 90, status: m.status,
    events: ev.rows.map(e => ({ id: Number(e.id), minute: e.minute, side: e.side, kind: e.kind, ...e.payload })) });
}
async function onlineLiveAction(req, res, id) {
  const account = await authenticatedAccount(req); if (!account) return send(res, 401, { error: 'unauthorized' });
  const input = await body(req);
  const c = await pool.connect();
  try {
    await c.query('BEGIN');
    const q = await c.query(`SELECT * FROM online_matches WHERE id=$1 AND live=true FOR UPDATE`, [id]);
    const m = q.rows[0];
    if (!m || (m.home_account !== account.id && m.away_account !== account.id)) { await c.query('ROLLBACK'); return send(res, 404, { error: 'match_not_found' }); }
    const side = m.home_account === account.id ? 0 : 1, team = side === 0 ? m.home_team : m.away_team;
    const minute = liveMinute(new Date(m.started_at).getTime(), Date.now(), liveSecPerMin);
    const effective = Math.max(1, minute + LIVE_DELAY_MINUTES);
    if (m.status !== 'pending' || effective > 90) { await c.query('ROLLBACK'); return send(res, 409, { error: 'too_late' }); }
    const prior = await c.query(`SELECT kind,payload FROM online_live_events WHERE match_id=$1 AND side=$2 ORDER BY id`, [id, side]);
    const action = validateLiveAction(team, prior.rows, input);
    if (!action) { await c.query('ROLLBACK'); return send(res, 400, { error: 'invalid_action' }); }
    const ins = await c.query(`INSERT INTO online_live_events(match_id,minute,side,kind,payload) VALUES($1,$2,$3,$4,$5) RETURNING id`, [id, effective, side, action.kind, action.payload]);
    await c.query('COMMIT');
    send(res, 200, { id: Number(ins.rows[0].id), minute: effective, kind: action.kind });
  } catch (e) { await c.query('ROLLBACK').catch(() => {}); throw e; } finally { c.release(); }
}
