# RELEASE EVIDENCE — KeeyX 1.0.0

Baseline audit 26 Desember 2026 (Asia/Jakarta) | branch `keeyx-gptx` | source HEAD `9a14cab623bfe3c35423ff108e2a9b5a0a930c08` | target 1.0.0.

**Release decision: NOT READY FOR RELEASE.** Semua tautan adalah run aktual yang dibaca via GitHub Actions API; status job/step diperiksa, bukan menyalin klaim phase. Tidak menjalankan CI baru atau mengunduh artifact pada audit ini.

| Evidence | SHA yang diuji | Status | Scope aktual |
|---|---|---|---|
| [Native 51964192481](https://github.com/keeyx666/Native-Project/actions/runs/51964192481) | 9a14cab623bfe3c35423ff108e2a9b5a0a930c08 | PASS | Job unit-tests: hygiene/native source boundary, JVM, tooling Data Pack, upload test report, Debug APK compile, cloud Xsave backend tests, server syntax, All Rank contracts — semua success. |
| [Backend 51964016326](https://github.com/keeyx666/Native-Project/actions/runs/51964016326) | ea408c170398ea6f2771f8e82cf47ffd330f4c54 | PASS | Node tests + PostgreSQL16 clean install, critical schema contracts. Root trees dibandingkan: hanya CHANGELOG.md dan docs berbeda dari audit HEAD. |
| [Native 51963670978](https://github.com/keeyx666/Native-Project/actions/runs/51963670978) | 21b72f862b46dfdce5e5cb16e348f02f32b0f47f | PASS | Native automated suite untuk PHASE401 combined online replay. |
| [Backend 51963670958](https://github.com/keeyx666/Native-Project/actions/runs/51963670958) | 21b72f862b46dfdce5e5cb16e348f02f32b0f47f | PASS | Node tests + complete migration chain through 056 clean DB, schema check. |
| [Capacity 51963670962](https://github.com/keeyx666/Native-Project/actions/runs/51963670962) | 21b72f862b46dfdce5e5cb16e348f02f32b0f47f | PASS (isolated) | disposable PostgreSQL16, localhost SMTP sink, staged live-sync/mixed/cloud/OTP load pool 10 & 20, compare pool, enforce gates, upload report — all steps success. Compared backend tree recursively with HEAD: only README.md differs. |
| [Native 51964147230](https://github.com/keeyx666/Native-Project/actions/runs/51964147230) | 13f4face54de94124f69a6e5d32c208b356ff156 | CANCELLED | Not counted as PASS; later HEAD Native success. |

Capacity report: artifact ID 17918052943, name keeyx-backend-capacity-staging, size 14,560 bytes, digest sha256:a5a1b95685e184ff72608be43ffb3961ae221504943b1a61d5504536575d91b2, not expired at audit. Artifact contents and exact latest VU/percentiles/throughput/error rate NOT READ; retrieve before making metric claims. Prior handoff figures are historical, not production SLO. No real-world concurrent-user test or inbox delivery certification.

## Source evidence (immutable audit HEAD)
- [app/build.gradle](https://github.com/keeyx666/Native-Project/blob/9a14cab623bfe3c35423ff108e2a9b5a0a930c08/app/build.gradle): versionName defaults 1.0.0, versionCode 10008, applicationId com.keey.x, SDK 26/35, Java 17, release signing and R8. Obfuscation of pack passwords is not a security boundary.
- backend/src/server.js calls simulateOnlineLiveMatch at line 2573 and simulateOnlineMatch at 2598; 056 result table with canonical payload, checksums, signing metadata. NativeOnlineApiClient reportServerResult/reportLive and GameScreens ~6760/7997/8014 consume receipt. No claim that device E2E passed.
- SaveFileCodec ~192–224 validates external .Xsave strict envelope & signature. server.js ~2221 competitive-save is fail-closed; not a completed eligibility feature.
- KeeyXLocale.java fallback id and only id/en; MainActivity chooser uses availableTags. Directive requires en fallback and System Default. FAIL.
- MusicPlaybackService implements audio focus, sleep timer, foreground lifecycle; source presence not device proof. NativeVipFeatureGate requires verified entitlement.
- PHASE401 addendum supersedes older checkpoint assertions. Capacity status pending in addendum is now resolved to isolated CI PASS; device and moderation blockers remain open.

## Remaining release gate
| Gate | Status |
|---|---|
| Native JVM / debug compilation (audit HEAD) | PASS |
| Backend Node and clean PostgreSQL migration (identical backend source) | PASS |
| Isolated capacity workflow (identical backend source except README) | PASS, metrics pending review |
| Device full UI/UX/portrait/landscape/music/gameplay/i18n | NOT TESTED; locale mismatch FAIL |
| Real staging OTP/MFA, recovery drill and two-device E2E | NOT TESTED |
| Competitive save authority and account sanctions/appeal | PARTIAL/critical blocker |
| Anti-tamper/VIP abuse tests, full monitoring/rollback | PARTIAL / NOT TESTED |
| Proven asset rights, validated runtime 3D/performance | NOT TESTED |
| Signed release APK on integrated source, physical device, crash/ANR, final policy/release docs | NOT TESTED |

Historical reports (including older release checklists and handoff) are retained; do not infer present build/production readiness from them. Signed release workflow query did not return usable results in this audit. No new APK, deployment, real-money activity, or branch changes outside documentation target.
