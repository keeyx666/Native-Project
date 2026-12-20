# PHASE350 — Branch Consolidation and PES18 Target Correction

Date: 2026-12-20
Base: `main` at `c7c79528c50e94b50625dc10cf6950f6789e0271`

## Objective

Consolidate useful work from the remaining KeeyX branches without replacing the current `main` snapshot, losing existing features, or promoting unverified model data.

This phase records the verified branch inventory and the safe integration order. It does not claim that the open feature branches have been merged.

## Current authoritative target

The user selected **PES 2018**, matching the PES18 release assets. PES21-specific rig mapping and the PES16 Body v11 source archive are not valid production substitutes for PES18 assets.

- The mounted `New.Body.Global.Model.v11.zip` inventory uses `Assets/pes16/` paths.
- The PES18 release asset `MINI.PATCH.PES18.V1.zip` is listed in the KeeyX release, but its binary contents have not yet been inspected in this session.
- PHASE349's PES21 animation-rig mapping is therefore superseded for the current PES18 deliverable. Keep its historical audit record; do not use it as the PES18 production rig.
- No PES18 skinned GLB or runtime model integration is claimed complete.

## Branch inventory checked

Open PRs and branch heads were read from GitHub on 2026-12-20.

| PR | Branch | Scope | Decision |
|---|---|---|---|
| #1 | `feature/body-v11-asset-downloader` | Native asset downloader | Do not merge stale branch; the rebased implementation is already represented by merged PR #13. |
| #3 | `feature/email-cloud-sync` | Email account and career cloud sync | Rebase/integrate selectively after Android unit-test failure is fixed and rerun. |
| #4 | `feature/ml-index-ui` | Master League native UI | Rebase/integrate selectively; large overlapping Java changes and failing build/validation require conflict resolution and tests. |
| #7 | `feature/manual-wallet-topup` | Wallet, GM ledger, migrations | Do not merge wholesale. Resolve migration-number collision and provide a safe upgrade path for existing databases first. |
| #14 | `phase335-body-v11-arm-skinning-gate` | Historical Body v11 conversion gate | Retain as historical evidence; update target assumptions in follow-up PES18 work. |

Additional branch findings:

- `feature/body-v11-native-integration` is already merged through PR #13; avoid duplicate downloader commits.
- `chatgpt-access-check` includes removal of YouTube from the native music panel; do not import that removal because the intended native YouTube Intent handoff must remain available.
- `fix/music-overlay-cassette-sync` and `ui/ml-header-logo-video-reference` have already had their relevant changes merged through PRs #5 and #6.
- `feature/pes18-cpk-toc-mapper` has no commits ahead of current `main`; its work is already present.
- `rapikan-repo` is a historical ZIP/repository snapshot branch, substantially behind and diverged. Do not merge its snapshot over current source.

## Verified CI snapshot

At the time of inspection:

- PR #1: unit tests passed; Android build failed.
- PR #3: backend contract passed; Android unit tests failed.
- PR #4: build and validation failed.
- PR #7: PostgreSQL migration tests and Node tests passed, but the branch documents unresolved migration collisions and explicitly warns against wholesale merge.
- PR #14: unit tests passed; documentation-only change.

Passing checks do not replace Android device validation or production database migration review.

## Required integration order

1. Keep current `main` as the baseline; do not force-push or replace it with a ZIP snapshot.
2. Integrate PR #4's Master League UI changes onto a fresh branch from current `main`, resolving shared Java files deliberately. Preserve the native-only UI, existing gameplay, VIP, music, and `.Xsave` behavior. Run unit tests and debug APK assembly before merge.
3. Integrate PR #3 cloud-sync changes after the UI baseline is stable. Preserve local recovery and conflict safeguards for `.Xsave`; fix Android tests and rerun backend and Android checks.
4. Reconcile PR #7's GM ledger and manual top-up changes against the migrations already in `main`. Use unique migration numbers and a tested upgrade path; never rewrite deployed migration history without a migration plan.
5. Re-audit all remaining feature branches for unique commits and overlapping files. Do not merge stale historical snapshots.
6. Resume PES18 model reconstruction only from actual PES18 release assets and verified PES18 skeleton/animation data.

## Non-regression requirements

Any integration must preserve:

- Native Android Java UI; no WebView/HTML/JavaScript/Capacitor UI.
- Existing `.Xsave` save, backup, restore, import/export, and compatibility behavior.
- Email login and account-scoped cloud sync.
- VIP entitlement, KXP wallet, and online league integrity.
- Music overlay, equalizer, volume controls, and native YouTube Intent handoff.
- Master League UI and gameplay features already present on `main`.

## Status

**Branch inventory complete; feature consolidation not yet complete.**

This phase creates an integration work baseline only. No feature PR is represented as merged by this document. Do not report a successful build, test run, APK, PES18 GLB, or runtime model integration unless a subsequent run directly verifies it.


## Follow-up integration audit — exact blockers

A second inspection of the PR metadata, changed-file lists, current migration directory, and Actions jobs found:

### PR #4 — Master League UI

- PR head: `dc9667753a4992938edbf0db25827288a71ad8b2`; its recorded base SHA is `f0ae0a6d14110427ca34ac678dc6d61d46185b56`, not the current main head.
- 248 changed files and 143 commits. Core overlapping files include `GameScreens.java`, `GameShell.java`, `CareerScreens.java`, `KxAccount.java`, `KxCassetteView.java`, and backend server/migration files.
- The latest PR validation job failed at **Run unit tests**; debug APK build and artifact verification were skipped. The separate build workflow also failed at its **Unit test** step. The available job summary does not expose the compiler/test stack trace, so the exact failing test is not asserted here.
- Do not merge the 248-file snapshot wholesale. Port coherent UI changes onto current main and resolve shared files before running the full checks.

### PR #3 — Email and cloud sync

- PR head: `25268ff2c6fe9db274deee043743de992ff0ee9f`; its recorded base SHA is `8eff62769cbf4ade8350526176abaff71a5e1d78`, older than current main.
- 70 changed files and 166 commits. It overlaps core UI/audio/account files as well as backend `server.js` and `migrate.js`.
- Migration numbering is incompatible with current main: PR #3 adds its own `031` through `037`, while current main already uses `031_online_european_qualifications.sql`, `032_online_league_14_day_schedule.sql`, `033_online_player_extended_stats.sql`, `034_cloud_career_saves.sql`, `035_vip_tier_schema.sql`, and `036_gm_accounts_ledger.sql`. Renumbering alone is not enough; overlapping schema semantics and migration runner order must be reconciled.
- The branch also modifies VIP entitlement/session, online competition, roster, and music files. Only the cloud-sync-specific delta should be ported after dependencies are mapped. Preserve the existing cloud save and recovery path on main.

### PR #7 — Wallet / GM ledger

- PR head: `f91073e7ad361beec52f93a5eb5456bdfbe48239`; its recorded base SHA is `a91d5f4a1b1240477a4efec777768bb741bccc81`, older than current main.
- The diff modifies historical migrations `020`, `022`, `024`, `026`–`030`, and `031`, and adds `035_gm_accounts_ledger.sql`. Current main already has the GM ledger at `036_gm_accounts_ledger.sql` and VIP schema at `035_vip_tier_schema.sql`.
- The migration runner changes and checksum-baseline behavior require a forward-only upgrade design for databases that already applied the existing migrations. Do not rewrite historical migration files or import the branch's duplicate 035 ledger.
- Node and PostgreSQL migration checks passed on the branch, but those checks do not prove a safe upgrade from the current main database state.

## Updated status

The current main head remains unchanged. This audit has not merged feature code. The next implementation work is a selective three-way port, starting with the Master League UI's non-conflicting additions, followed by cloud-sync-only backend/native changes and a forward-only wallet migration. If a file's ancestry or behavior cannot be proven, preserve main's version and record the unresolved item rather than guessing.


### PR #4 — three-way ancestry and source-snapshot check

A direct comparison of `main` against `feature/ml-index-ui` confirms the branch is **diverged**, with 143 commits ahead and 1,007 commits behind the current main tip. The common ancestor is `f0ae0a6d14110427ca34ac678dc6d61d46185b56`.

The five central Android files were also fetched from both refs. Their branch snapshots are all shorter than the current main versions:

| File | Current main bytes | PR #4 bytes |
|---|---:|---:|
| `KxMasterLeague.java` | 133,676 | 132,299 |
| `KxMlPages.java` | 63,689 | 61,866 |
| `GameShell.java` | 56,904 | 53,572 |
| `GameScreens.java` | 361,782 | 360,636 |
| `MainActivity.java` | 158,871 | 153,686 |

This is direct evidence that copying these whole files from PR #4 would replace newer current-main content. The shorter byte count alone does not prove which individual behavior differs, but it is sufficient to reject whole-file replacement as a safe integration strategy.

**Decision:** no PR #4 application files are copied or cherry-picked in this step. The next valid route is a true three-way source merge against the common ancestor, followed by tests. The available GitHub connector can read/create Git objects and branches but does not provide a local Git rebase/cherry-pick workflow; a safe merge of these multi-hundred-kilobyte Java files cannot be manufactured from truncated diff snippets. Keep the branch open and draft; do not claim its UI has been integrated.

### Current-main protection

- `main` still points to `c7c79528c50e94b50625dc10cf6950f6789e0271`.
- Integration branch `integration/phase350-pes18-branch-consolidation` now contains the expanded audit only.
- PR #26 remains a draft documentation PR; no app/backend code has been promoted.


### PR #4 — additional-class overlap check

The PR #4 file list labels 24 Java classes as newly added (including the Master League screen classes, helper classes, and tests). A separate directory listing of current `main` confirms that **all 24 paths already exist on main**. Therefore they are not missing modules that can safely be copied as new files. Their contents may have evolved independently; path existence is not proof of content equality.

The PR's actual remaining value must be identified from line-level three-way differences in existing files and from any behavior not already present in current main. Do not copy those 24 files over main based solely on their PR status being `added`.

### Integration conclusion for this pass

- PR #4 does not provide a safe whole-branch merge candidate.
- No application source file was changed by this audit pass.
- The only safe action available with current access was documenting the verified overlap and preserving both branch histories.
- To complete the code merge correctly, a Git-capable workspace must perform a three-way merge using common ancestor `f0ae0a6d14110427ca34ac678dc6d61d46185b56`, then run `:app:testDebugUnitTest` and `:app:assembleDebug`. Until that is done, PR #4 remains unmerged and its UI work is not certified against current main.

### PR #4 — selective music and online-season audit

The following files were fetched from both `main` and `feature/ml-index-ui`:

- `KxTheme.java`: blob SHA is identical on both refs. The VIP-only theme guard is already in main.
- `SaveGuard.java`: blob SHA is identical on both refs. The unknown-save-schema guard is already in main.
- `KxMusicOverlay.java`: both refs contain the mute synchronization, decor layout listener, and frame-driven cassette rotation markers. Current main is 69,217 characters versus 64,111 on PR #4, so the PR snapshot is older/smaller and must not replace main. PR #4's overlay patch also removes parts of the video/YouTube panel controls; do not import that removal because the native YouTube handoff is a required feature.
- `MusicEqualizer.java`: exists on PR #4 but is absent at the same path on current main. However, PR #4's associated `MusicPlaybackService.java` patch is a broad older rewrite touching mute state, track gaps, volume/fade behavior, and player lifecycle. The current main service is larger (169,134 characters versus 151,786 on PR #4) and does not contain the PR's equalizer integration. The class cannot safely be copied alone without mapping `EqPresets`, audio-session lifecycle, service actions, and current music behavior. No equalizer code was ported in this pass.
- `online-player-aging.mjs` and `online-player-regeneration.mjs`: their blob SHAs are identical on main and PR #4; these modules are already present.
- `online-league-management.mjs` and `server.js`: PR #4 snapshots differ and are shorter than main. Current main already imports `ageRosterForNextSeason`, `simulateScheduledFixture`, and the online league management functions. Do not replace the current server or league manager with the older PR snapshots.
- Migrations `031`, `032`, and `033` were identical on both refs; the existing main migration sequence remains authoritative.

**Decision:** no code was copied from these files. The PES18/ML work stays protected from older PR snapshots. The remaining isolated candidate is the equalizer capability, which requires a separate native audio integration against current main and explicit preservation of YouTube Intent controls; it is not yet implemented or tested.
