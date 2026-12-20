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
