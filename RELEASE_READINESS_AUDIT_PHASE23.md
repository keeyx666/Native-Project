# KeeyX Release Readiness Audit — Phase 23

Audit date: 2026-12-14
Scope: current `Native-Project-main` source tree only. This is a preliminary source/configuration audit, not a certification or penetration test.

## Executive decision

**RELEASE BLOCKED. Do not publish this source as a production release yet.** Several foundational release requirements are not implemented or cannot be verified in this environment.

## Checks observed

| Area | Observation | Status |
|---|---|---|
| Package identity | `applicationId` is `com.x.keeyx2`; minSdk 26; targetSdk 35 | Observed |
| Backup | Manifest sets `android:allowBackup="false"` | Pass for this setting |
| Cleartext/network config | No explicit cleartext opt-in or network security config found; Android platform defaults apply | Needs final merged-manifest review |
| Network/backend | Manifest has no `INTERNET` permission; no account/VIP backend client or endpoint integration found | **Blocker** |
| VIP entitlement | Policy and entitlement adapter exist, but there are no production call sites in app source | **Blocker** |
| Signature verification | Verifier is an injected interface; no production cryptographic verifier/public-key configuration found | **Blocker** |
| VIP feature enforcement | No integration found connecting VIP checks to actual premium feature entry points | **Blocker** |
| Build workflow | Debug workflow exists; update workflow expects GitHub signing secrets and alias `keeyx` in PKCS12 keystore | Must verify against actual release keystore |
| Release hardening | `minifyEnabled false`; no release shrink/obfuscation configuration | Review before release; not a security boundary by itself |
| Tests | Five JVM test source files exist, including VIP and save tests | Tests not executed here |
| Toolchain | Java 21 exists; Gradle, Android SDK build tools, and `apksigner` are not installed in this environment | **Build/sign verification blocked** |
| Secret scan | No keystore/private-key/google-services files or common token patterns found by this limited scan | Preliminary only; not a full secret scanner |
| WebView | Existing workflow rejects WebView/JS bridge patterns in app source | Must still inspect full runtime behavior and all features |

## Required before release

1. Implement a real authenticated HTTPS account/VIP API and a concrete cryptographic response verifier using a public key embedded in the app. Never embed private signing keys or payment secrets in the APK.
2. Connect the entitlement policy to every VIP feature. Free features must remain accessible; premium features must fail closed when account status is missing, expired, invalid, or belongs to another account.
3. Validate VIP entitlements and all purchases/top-ups on the server. The `.Xsave` file must never grant VIP. Server-side PvP results and balances must not trust client save data.
4. Confirm the production keystore type, alias, passwords, certificate fingerprint, and continuity with the currently installed app. Do not rotate signing identity accidentally.
5. Run Gradle unit tests, lint, release build, `apksigner verify`, and inspect the final merged manifest and APK permissions.
6. Test install and update paths on real Android devices, including existing-user update, offline use, account switch/logout, expired VIP, corrupted/imported `.Xsave`, backup/restore, and rollback.
7. Perform dependency vulnerability review, full secret scanning, privacy/data safety review, crash/performance testing, and server-side security testing.

## Important product rules retained

- `.Xsave` import/export is not itself a VIP feature.
- Editing a save cannot grant VIP or alter server-verified payment/account entitlements.
- VIP-only features remain gated by verified account entitlement.
- Invalid/corrupt saves must be rejected safely without silently deleting or overwriting the user's original save.

## Limits of this audit

This report does not claim the app is secure, production-ready, fully native across every feature, or successfully built. No Android build, runtime test, penetration test, backend test, or signing-certificate comparison was possible in this environment.
