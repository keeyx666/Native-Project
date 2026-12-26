## Latest continuation checkpoint — 26 December 2026

Use this as the current resume point. The historical checkpoint below records the earlier audit; it must not override this newer state.

- Repository: `keeyx666/Native-Project`
- Working branch: `KeeyX-UI-Reference-Audit`
- Current source HEAD: `9c96e87cd65a81ce61611715800277c7792b4373` (five commits after historical checkpoint `59421e8cc90f4634e252ec6f50471ebff15e0ca9`)
- PR [#56](https://github.com/keeyx666/Native-Project/pull/56): open, Draft, not merged; base is `KeeyX-Duel`.
- `main` verified unchanged at `bdd0a09a88b1a693df15076ee48631c45f6a3367`.

### Work completed after the historical checkpoint

Do not repeat these code changes or their regression tests:
1. Floating Dock Music now opens `KxMusicPanelActivity` directly instead of foregrounding `MainActivity`; `MusicDockLaunchPolicyTest` covers the route.
2. `SeasonData.availableLeagues()` keeps the built-in league catalogue and appends valid positive numeric custom competition IDs from `iml_news_leagues_v1.leagues`; `SeasonDataTest` covers ordering, duplicates and invalid entries.
3. Mod replacement now stages copied files before promotion, preserves the previous install as a backup, and attempts rollback when promotion fails; `ModInstallTransactionTest` covers success, backup failure, promotion failure and failed restore.
4. SAF temporary/backup document MIME type lookup uses a `ContentResolver.query()` cursor. Physical SAF-provider behavior is still unverified.

### Latest CI and Release evidence

Both workflows ran on source HEAD `9c96e87cd65a81ce61611715800277c7792b4373`:
- Native CI [51867686710](https://github.com/keeyx666/Native-Project/actions/runs/51867686710): SUCCESS.
- Signed Release [51867686713](https://github.com/keeyx666/Native-Project/actions/runs/51867686713): SUCCESS, including regression tests, signed APK build, signature, package ID, alignment and checksum verification.

Latest APK:
- File: `KeeyX-1.0.0-release.apk`
- Application ID: `com.keey.x`
- Size: `73,926,941` bytes
- APK SHA-256: `b17e5701dd8cc635c67b30cb6e9c8fa0761c06aa63c384a6e5a8e70bb1e31077`
- Signing certificate SHA-256: `9a185fcda54fb30c40ce40250a3b19ee0b72f9f9c5529bab811c07f2a7779d85`
- Artifact ID: `17880667156`

The APK and the mapping-file entries in the downloaded artifact's `SHA256SUMS.txt` were checked and both returned `OK`. The hash above is the APK file hash, not the artifact ZIP digest.

### Remaining blockers — do not mark the full launch audit complete

**Online backend is not configured/live.** The latest Native CI and Release logs show these public build variables empty:
- `KEEYX_API_BASE_URL`
- `KEEYX_VIP_PUBLIC_KEY_BASE64`
- `KEEYX_GOOGLE_WEB_CLIENT_ID`

`backend/README.md` describes a deployable backend foundation, not a hosted service. Required operator work includes HTTPS API hosting, PostgreSQL, Google Web OAuth Client ID, SMTP, OTP HMAC secret, RSA private/public key configuration and the corresponding GitHub Actions Variables/Secrets. Payment and admin features have additional backend-only credentials and setup. Never request or paste private secrets into chat. Until service deployment and integration tests succeed, treat Google sign-in, VIP entitlement, X League/X Majesty/All Rank live APIs and cloud services as unavailable.

**Physical-device certification is pending.** CI cannot verify update installation, app-data preservation, UI responsiveness, SAF provider behavior, actual imported save data, music playback, Floating Dock permissions or output routing on the user's Android phone. Test using a backup copy of the real `.Xsave`; do not risk the only save.

### Next work

1. Resolve backend hosting/configuration once the operator has supplied or configured the required service-side credentials and domain.
2. Run the physical-device regression pass described above and record pass/fail evidence.
3. Fix only newly confirmed defects; do not repeat the Music route, dynamic league, mod staging/rollback or build/signing work.
4. Keep PR #56 open and Draft until the owner explicitly approves the next PR state. Do not merge.
5. Never modify `main`.

---

# KeeyX UI Reference — Full Audit Checkpoint

Date: 26 December 2026 (Asia/Jakarta)

## Resume point — do not repeat completed work

Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-UI-Reference-Audit`  
Base branch: `KeeyX-Duel`  
Audited app-source HEAD: `287934cf28cf0610cf4e8b371e4414fc7e66f825`  
PR: [#56 — Implement KeeyX PES2018 UI reference coverage](https://github.com/keeyx666/Native-Project/pull/56)  
PR state at audit: open, draft, mergeable; not merged.  
Protected `main` at audit: `bdd0a09a88b1a693df15076ee48631c45f6a3367` — unchanged.  
Base `KeeyX-Duel` at audit: `6df3182b66bd6c52aab6d99dcc2609ed60bb422a`.

The PR contains 9 changed files:
1. `.github/workflows/build-keeyx-ui-reference.yml`
2. `.github/workflows/test-native.yml`
3. `app/build.gradle`
4. `app/src/main/java/com/keey/x/GameScreens.java`
5. `app/src/main/java/com/keey/x/GameShell.java`
6. `app/src/main/java/com/keey/x/KxMlEntry.java`
7. `app/src/main/java/com/keey/x/VolumeService.java`
8. `app/src/test/java/com/keey/x/GameShellNavigationTest.java`
9. `docs/KEEYX_UI_REFERENCE_AUDIT.md`

## Verified CI and Release artifact

Latest audited app source commit `287934cf28cf0610cf4e8b371e4414fc7e66f825`:
- Release workflow run **51864387347**: SUCCESS — [run link](https://github.com/keeyx666/Native-Project/actions/runs/51864387347).
- Native regression workflow run **51864387419**: SUCCESS — [run link](https://github.com/keeyx666/Native-Project/actions/runs/51864387419).

Release properties:
- Version name: `1.0.0`
- Version code: `10008`
- Android application ID: `com.keey.x`
- minSdk 26; targetSdk 35; Java 17.
- R8 minification and resource shrinking enabled.
- APK signature: APK Signature Scheme v2 verified.
- Package ID and zip alignment checks passed.
- Release signer certificate SHA-256: `9a185fcda54fb30c40ce40250a3b19ee0b72f9f9c5529bab811c07f2a7779d85`.
- This certificate fingerprint matches the previous signed KeeyX release workflow run `51501782909`; the signing identity is consistent with the recorded prior release. Physical in-place update installation has not yet been tested.

Artifact run: [51864387347](https://github.com/keeyx666/Native-Project/actions/runs/51864387347)  
Artifact ID: `17879052267`  
Artifact name: `KeeyX-1.0.0-release`  
APK file SHA-256: `75cdbd3e8c51510e09504f20d8f8287686c6d72663124ec38c66fa15475054df`  
R8 mapping SHA-256: `b8ee4abba380c63b0cceb1e3fd3ba10fa2900a581bf19cdbcad30bd510779fa5`  
Artifact ZIP SHA-256 digest from GitHub: `faae1e49c49ef4a0d85766a597d8d6a5f2d83b4e936b2032a47c6e4d84ff94c2`.

The latest artifact was downloaded, extracted, and its `SHA256SUMS.txt` was checked locally; both APK and mapping returned `OK`. The older Release artifact from run `51864041678` had incorrect relative paths in `SHA256SUMS.txt`; this was corrected in the workflow, and the latest artifact contains working flat paths. Do not use the older artifact as the preferred download.

## Implemented UI work audited

- X Legacy landing page has six entry cards: Career, Squad, Transfer, Tactics, Training, Facilities & Assets.
- Database tabs now expose Pemain, Tim, Liga, Kompetisi, Lainnya. Player/team/league/competition screens use active-save data; no fabricated rows are inserted. Without an active save, the UI prompts to open/import `.Xsave`.
- Settings navigation now exposes Umum, Tampilan, Kontrol, Audio, Penyimpanan, Online, Update, Tentang, while retaining existing VIP/theme/assets/music/account/wallet routes.
- Audio is a hub to Music and Floating Dock settings.
- Mod & Aset categories exist: Semua, Wajah, Kit, Stadion, Bola, Scoreboard, Tema UI, Lainnya. User selects category during install; archive contents are not auto-classified.
- Floating Dock defaults to the three controls visible together on new preference state; compact single-vinyl mode remains an explicit preference. S/M/L sizing, fine slider, opacity, edge visibility, gap, and remembered position are present.
- Release build was separated from Debug build; Debug package gets `.uipreview` suffix, while Release retains production ID `com.keey.x`.
- Settings Update opens the GitHub Releases page and changelog; About page has Telegram and repository links.

## Audit findings — unresolved / do not claim complete

### P0/P1 — Online backend is not deployed/configured

This is a confirmed blocker, not a guess:
- Native CI log for run `51864387419`, job `160346600250`, shows these workflow variables empty:
  - `KEEYX_API_BASE_URL`
  - `KEEYX_VIP_PUBLIC_KEY_BASE64`
  - `KEEYX_GOOGLE_WEB_CLIENT_ID`
- The workflow emitted: `KEEYX_API_BASE_URL is not configured ... live online features will stay unavailable`.
- `backend/README.md` explicitly says this is a deployable backend foundation, not a live hosted service; it requires an operator-owned PostgreSQL database, Google OAuth Web Client ID, SMTP, OTP HMAC secret, RSA private key, and a deployed HTTPS API.
- Therefore the Release APK is signed and build-verified for native UI/offline functionality, but login, live X League, X Majesty/All Rank API, cloud services and Google sign-in must not be described as operational from this build. No backend URL is recorded in the repository docs. Do not guess one from a Pages/Cloudflare dashboard URL.
- Next action requires the owner/operator to deploy and security-configure the backend, then set the correct GitHub Actions Variables/Secrets. Rebuild Release after those variables exist.

### P1 — No physical-device certification yet

CI proves JVM/unit regression, Java/Android compilation, Release signing, package ID, alignment and checksum. It does not prove UI fidelity or runtime stability on a phone. Still required:
- Install as an update over the actual installed `com.keey.x` build (same signer confirmed from workflow logs), and verify app data is preserved.
- Test portrait/landscape, navigation, database with a real `.Xsave`, search, league/competition navigation.
- Test mod ZIP/CPK import, SAF folder permissions, deletion and restart persistence.
- Test Floating Dock permission/VIP gate, three-icon default, compact mode, size presets, drag/edge visibility, mute and playback.
- Test phone speaker, Bluetooth/TWS and wired headset behavior, music/background audio, orientation changes and process restart.
- Test import/export and save round-trip on a copy of a real save; never risk the only source save.

### P2 — Known feature boundaries

- `Facilities & Assets` quick entry routes to the existing Mod PES workshop; it is not a complete stadium/facilities management simulation.
- Mod categories are manually assigned by the user; KeeyX does not inspect archives and infer contents.
- Body Global Model v11 screen verifies/downloads the source archive only. Model assembly, installation and in-game deformation are not verified.
- The PES 2018 console gameplay video is used for workflow reference (manager/team setup, transfer, squad, tactics, match and report), not proof that the Android app reproduces the console match engine or its proprietary UI one-to-one.
- Resolved after the historical checkpoint: `SeasonData.availableLeagues()` now preserves the built-in catalogue and appends valid positive numeric custom IDs from `iml_news_leagues_v1.leagues`. This behavior has regression coverage on the latest branch. It still only displays competition state present in the imported save.
- Database/Kompetisi enumerates saved European phase keys plus links to online worlds; it is not a general catalogue of every possible domestic cup.

### P2 — CI interpretation

- `.github/workflows/test-native.yml` makes missing live API origin a notice so offline/native tests and builds can succeed. This is valid for offline build confidence but means green CI is not evidence of live online service readiness.
- The Release workflow currently also allows an empty API origin. This is why the artifact builds despite online configuration being absent. Keep the limitation explicit until backend deployment is done.
- The test suite covers native JVM tests, PESDB tooling, FACE/body.skl crosswalk, GANI parser, DT13 audit evidence, PHASE400 source extraction, cloud `.Xsave` backend validation, backend syntax and All Rank contracts. These tests do not replace device or real service integration tests.
- Release workflow stores the R8 mapping in the same downloadable Actions artifact as the APK. On a public repository, do not assume that Actions artifacts are private. Review whether to keep the mapping out of the public artifact or encrypt/store it in a private location before future public releases.

## Next-chat instruction

Resume from this checkpoint. Do not repeat the PR diff review, workflow setup, unit/PES parser tests, Release build, signature verification, artifact download, or checksum verification already completed above.

The next work should focus on:
1. Resolve the backend deployment/configuration blocker (or explicitly scope this app build to offline-only until that is done).
2. Continue the Database dynamic-league coverage review if the target `.Xsave` requires non-catalogue competition IDs.
3. Run a physical-device regression pass with a backup copy of a real save.
4. Only then decide whether PR #56 is ready to leave draft/merge. Do not merge without explicit owner approval.

Do not modify `main`.
