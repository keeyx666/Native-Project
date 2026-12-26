import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const root = new URL('../../', import.meta.url);
const loadTestUrl = new URL('backend/ops/capacity-loadtest.mjs', root);
const extendedLoadTestUrl = new URL('backend/ops/capacity-extended-loadtest.mjs', root);
const smtpSinkUrl = new URL('backend/ops/capacity-smtp-sink.mjs', root);
const capacityGatesUrl = new URL('backend/src/capacity-gates.mjs', root);
const loadTest = await readFile(loadTestUrl, 'utf8');
const extendedLoadTest = await readFile(extendedLoadTestUrl, 'utf8');
const smtpSink = await readFile(smtpSinkUrl, 'utf8');
const capacityGates = await readFile(capacityGatesUrl, 'utf8');
const workflow = await readFile(new URL('.github/workflows/backend-capacity-staging.yml', root), 'utf8');

function assertNodeSyntax(url, label) {
  const result = spawnSync(process.execPath, ['--check', fileURLToPath(url)], { encoding: 'utf8' });
  assert.equal(result.status, 0, result.stderr || label + ' has a syntax error');
}

test('capacity workload scripts and local SMTP sink pass Node syntax validation', () => {
  assertNodeSyntax(loadTestUrl, 'base capacity load test');
  assertNodeSyntax(extendedLoadTestUrl, 'extended capacity load test');
  assertNodeSyntax(smtpSinkUrl, 'SMTP sink');
  assertNodeSyntax(capacityGatesUrl, 'capacity gate evaluator');
});

test('base capacity load test is fenced to a local disposable database and local API', () => {
  assert.match(loadTest, /allowedHosts = new Set\(\['localhost', '127\.0\.0\.1', '::1'\]\)/);
  assert.match(loadTest, /keeyx_capacity_test/);
  assert.match(loadTest, /remote databases are blocked/);
  assert.match(loadTest, /production and remote hosts are blocked/);
});

test('capacity workload seeds 10,000 accounts separately from active virtual users', () => {
  assert.match(loadTest, /readArg\('--accounts', '10000'\)/);
  assert.match(loadTest, /seedSyntheticData\(pool, syntheticAccountCount, maxVus\)/);
  assert.match(loadTest, /const activeIndexes = Array\.from/);
  assert.match(loadTest, /const activeUsers = activeIndexes\.map/);
  assert.match(loadTest, /const user = seed\.activeUsers\[workerId\]/);
  assert.doesNotMatch(loadTest, /const activeIds = ids\.slice/);
});

test('base capacity workload covers online live sync and mixed backend routes', () => {
  assert.match(loadTest, /\/v1\/online\/live\//);
  assert.match(loadTest, /\/v1\/chat\/messages/);
  assert.match(loadTest, /\/v1\/cloud\/saves/);
  assert.match(loadTest, /\/v1\/cloud\/usage/);
  assert.match(loadTest, /\/v1\/online\/all-rank/);
  assert.match(loadTest, /\/v1\/online\/queue/);
  assert.match(loadTest, /apiPoolMaxPerProcess/);
  assert.match(loadTest, /perRoute/);
  assert.match(loadTest, /chat_read/);
  assert.match(loadTest, /leaderboard/);
});

test('capacity report captures the All Rank index access plan', () => {
  assert.match(loadTest, /inspectAllRankRankLookup/);
  assert.match(loadTest, /EXPLAIN \(ANALYZE, BUFFERS, FORMAT JSON\)/);
  assert.match(loadTest, /all_rank_monthly_standings_rank_key_idx/);
  assert.match(loadTest, /usesRankKeyIndex/);
  assert.match(loadTest, /club_name DESC,account_id DESC/);
  assert.match(loadTest, /activeAccountsSpread/);
});

test('all capacity workloads use the shared per-route gate evaluator', () => {
  assert.match(loadTest, /evaluateCapacityGates/);
  assert.match(extendedLoadTest, /evaluateCapacityGates/);
  assert.match(extendedLoadTest, /routeP95Ms/);
  assert.match(extendedLoadTest, /routeErrorRatePercent/);
  assert.match(extendedLoadTest, /additionalP95Ms: \{ full_otp_flow:/);
  assert.match(capacityGates, /route:/);
  assert.match(capacityGates, /failedLatencyChecks/);
  assert.match(capacityGates, /failedErrorRateChecks/);
});

test('extended capacity test performs signed cloud-save upload/download roundtrips', () => {
  assert.match(extendedLoadTest, /signXsaveEnvelope/);
  assert.match(extendedLoadTest, /cloud_save_roundtrip/);
  assert.match(extendedLoadTest, /x-keeyx-expected-revision/);
  assert.match(extendedLoadTest, /cloud_upload/);
  assert.match(extendedLoadTest, /cloud_download/);
  assert.match(extendedLoadTest, /cloudSaveStageUserCount/);
  assert.match(extendedLoadTest, /userOffset/);
  assert.match(extendedLoadTest, /cloud_save_stage_user_pool_too_small/);
  assert.match(extendedLoadTest, /sha\(downloaded\)/);
  assert.match(extendedLoadTest, /XSAVE_ED25519_PRIVATE_KEY_PATH/);
  assert.match(extendedLoadTest, /keeyx_capacity_test/);
  assert.match(extendedLoadTest, /remote databases are blocked/);
  assert.doesNotMatch(extendedLoadTest, /https:\/\/api\.resend\.com/i);
});

test('extended capacity test proves same-slot compare-and-swap under concurrent writers', () => {
  assert.match(extendedLoadTest, /runCloudSaveConcurrency/);
  assert.match(extendedLoadTest, /capacity-conflict-check/);
  assert.match(extendedLoadTest, /attempts = 24/);
  assert.match(extendedLoadTest, /cloud_save_revision_conflict/);
  assert.match(extendedLoadTest, /winners\.length === 1/);
  assert.match(extendedLoadTest, /conflicts\.length === attempts - 1/);
  assert.match(extendedLoadTest, /cloud_save_concurrency/);
  assert.match(extendedLoadTest, /downloadDigestMatches/);
});

test('extended capacity test proves legacy save inserts synchronize the revision head', () => {
  assert.match(extendedLoadTest, /runLegacyCloudSaveHeadSync/);
  assert.match(extendedLoadTest, /INSERT INTO cloud_career_saves/);
  assert.match(extendedLoadTest, /cloud_career_save_heads/);
  assert.match(extendedLoadTest, /seededLegacyRevision: 7/);
  assert.match(extendedLoadTest, /Number\(body\.revision\) === 8/);
  assert.match(extendedLoadTest, /historyRevisions/);
  assert.match(extendedLoadTest, /cloud_save_legacy_sync/);
});

test('extended capacity test executes the complete OTP email-to-session flow through localhost only', () => {
  assert.match(extendedLoadTest, /otp_email_verify/);
  assert.match(extendedLoadTest, /\/v1\/auth\/email\/otp\/request/);
  assert.match(extendedLoadTest, /\/v1\/auth\/email\/otp\/verify/);
  assert.match(extendedLoadTest, /CAPACITY_SMTP_SINK_URL/);
  assert.match(extendedLoadTest, /readDeliveredCode/);
  assert.match(extendedLoadTest, /fullOtpFlowLatencyMs/);
  assert.doesNotMatch(extendedLoadTest, /https:\/\/api\.resend\.com/i);
});

test('SMTP capture service binds only to loopback and stores OTP codes in ephemeral memory', () => {
  assert.match(smtpSink, /const smtpHost = '127\.0\.0\.1'/);
  assert.match(smtpSink, /inbox = new Map\(\)/);
  assert.match(smtpSink, /httpServer\.listen\(httpPort, smtpHost/);
  assert.match(smtpSink, /smtp\.listen\(smtpPort, smtpHost/);
  assert.doesNotMatch(smtpSink, /0\.0\.0\.0/);
});

test('capacity workflow is scoped to the active branch and isolated PostgreSQL 16', () => {
  assert.match(workflow, /workflow_dispatch:/);
  assert.match(workflow, /push:/);
  assert.match(workflow, /- keeyx-gptx/);
  assert.match(workflow, /ref: keeyx-gptx/);
  assert.match(workflow, /backend\/src\/\*\*/);
  assert.match(workflow, /backend\/migrations\/\*\*/);
  assert.match(workflow, /backend\/ops\/capacity-\*\.mjs/);
  assert.match(workflow, /postgres:16/);
  assert.match(workflow, /keeyx_capacity_test/);
  assert.match(workflow, /PG_POOL_MAX: "10"/);
  assert.match(workflow, /inputs\.max_vus \|\| '1000'/);
  assert.match(workflow, /SMTP_HOST: 127\.0\.0\.1/);
  assert.match(workflow, /XSAVE_ED25519_KEY_ID: keeyx-capacity-stage/);
  assert.match(workflow, /capacity-smtp-sink\.mjs/);
  assert.match(workflow, /capacity-extended-loadtest\.mjs/);
  assert.match(workflow, /Run backend test suite/);
  assert.match(workflow, /continue-on-error: true/);
  assert.match(workflow, /if: always\(\) && steps\.start-api\.outcome == 'success'/);
  assert.match(workflow, /Enforce all capacity gates/);
  assert.doesNotMatch(workflow, /secrets\./);
  assert.doesNotMatch(workflow, /^\s*- main\s*$/m);
});
