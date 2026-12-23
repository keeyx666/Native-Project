# KEEYX MASTER HANDOFF

> Last audited: 2026-12-23 (Asia/Jakarta)  
> Purpose: continue KeeyX Native from the current GitHub checkpoint without repeating completed work or importing stale branch logic.

## 1. Repository and working checkpoint

- Repository: https://github.com/keeyx666/Native-Project
- Working branch: `KeeyX-Update`
- **Do not work on or push to `main`.** All implementation, fixes, tests, and handoff updates belong on `KeeyX-Update`.
- Audited branch head: `070f730cf9176a65be914997a9f59b4af3ff53d0`
- Head commit: `docs: add KeeyX master handoff and branch audit` (2026-12-23 06:33:47 UTC).
- Code parent before this docs-only commit: `b06b55c6a45652175e504334b4e30613c83510c5` (`Remove obsolete direct-control match implementation`).
- `main` head at audit: `bdd0a09a88b1a693df15076ee48631c45f6a3367` (unchanged).
- Git comparison: `KeeyX-Update` is 981 commits ahead of `main`, 0 behind. It contains the current `main` history.
- Latest verified native CI:
  - Native unit tests run #1904: SUCCESS on current head `070f730cf9176a65be914997a9f59b4af3ff53d0` — https://github.com/keeyx666/Native-Project/actions/runs/51267014300
  - Build KeeyX run #528: SUCCESS on code parent `b06b55c6a45652175e504334b4e30613c83510c5` — https://github.com/keeyx666/Native-Project/actions/runs/51240439952
  - Native unit tests run #1903: SUCCESS on code parent `b06b55c6a45652175e504334b4e30613c83510c5` — https://github.com/keeyx666/Native-Project/actions/runs/51240439851
- Latest backend test run located during audit: run #146 SUCCESS at commit `50604c640d30c172d52f65cb7183203bb8e1f774`; this is **not** the current branch head. Do not describe it as a backend test of `070f730`.

## 2. Working rules

1. Start every task by checking the current `KeeyX-Update` head and relevant files. Do not rely on old chat memory or stale status text when GitHub can verify it.
2. Never merge a divergent branch wholesale. Compare its actual file changes with the current implementation, then port only a missing, still-valid behavior.
3. Do not delete historical branches, rewrite history, or change `main` without explicit instruction.
4. Treat CI success as compile/test evidence only. It does not replace real-device checks for audio routing, UI layout, performance, or data restore.
5. Keep `baseline/legacy-hybrid/` and `source-reference/` as read-only behavior/design references. Active app implementation belongs in native Android Java unless a task explicitly concerns the old editor.
6. When documentation conflicts with current code, inspect migration history and latest tests. Mark superseded decisions as historical; do not quietly revive them.

## 3. Architecture and source of truth

- Native Android package: `com.keey.x`; implementation is Java/Android Views.
- Key active areas:
  - Master League: `KxMasterLeague.java`, `KxMl*.java`, `KxMlPages.java`
  - Main game shell and tabs: `GameShell.java`, `GameScreens.java`
  - Music: `MusicPlaybackService.java`, `KxMusicOverlay.java`, `KxMusicBubble.java`, `KxCassetteView.java`, `MusicEqualizer.java`, `EqPresets.java`
  - Account/VIP: `KxAccount.java`, `KxLoginGate.java`, `NativeAccount*`, `NativeVip*`
  - Save: `SaveFileCodec.java`, `SaveGuard.java`, `XsaveSignatureVerifier.java`
  - Cloud save: `NativeCloudSaveApiClient.java`, `NativeCloudSaveCoordinator.java`
  - Online: `NativeOnlineApiClient.java`, `backend/src/online-league-management.mjs`, `backend/src/online-league-roster.mjs`, `backend/src/gm-ledger.mjs`
- Legacy references include `baseline/legacy-hybrid/index.html`, `source-reference/index.html`, legacy Java services and `native-*.js` bridges. Use them to compare behavior, not as proof that the behavior is already implemented in native code.

## 4. Product requirements and current implementation map

### X Legacy / Master League

- Native Master League has dedicated sections for Home, Transfer, Development, Finance, Me, and Season; its menu keeps the legacy screens reachable.
- Native screens include club, coach, development, player, transfer, finance, honours, reports, inbox/news, fixtures, and season views.
- Recent changes include persistent Master League inbox/read state, responsive portrait layouts, and clearer archived-history navigation.
- `KxMlPages.java` describes Finance/Season pages as read-only in important areas. Do not assume every legacy edit action has full native parity.
- Remaining parity work must be verified screen by screen against `source-reference/index.html` and the relevant baseline modules. The older `STATUS_CHECKPOINT.md` contains historical gaps and is not a current, complete release checklist.

### X League / Online League

- Native API covers league registration, membership, fixtures, roster, standings, movements, stats, transfers/offers, transfer budgets, and player contracts.
- Backend system-managed leagues use 20 unique accounts per league.
- The schedule distributes 38 rounds across a 14-day season; configured kickoff slots are 09:00, 16:00, and 19:00 WIB.
- Current regular Online League season registration fee: 25,000,000 GM.
- League season prizes and GM ledger processing are server-side. Scheduled league fixtures are separate from ad-hoc All Rank matchmaking.
- New UI commits disclose the seasonal GM fee before registration and require the official roster/lineup rules.
- Verify every reward, season-rollover, and fixture settlement change against the current backend tests and migrations.

### All Rank / ranking

- Current All Rank is a global monthly points leaderboard. Current points policy: win = 3, draw = 1, loss = 0; ranking sorts by points and goal difference.
- Profile and roster are server-owned. Native client selects exactly 11 starters and 13 substitutes from the official 30-player roster.
- New All Rank matches are points-only. `NativeOnlineApiClient.joinAllRank()` explicitly does not send or debit GM, and the server sets `all_rank_points_only` for new All Rank matches.
- Migration `042_all_rank_points_only.sql` marks new matches as points-only. Legacy matches retain their historical settlement behavior through their stored flag; do not apply the old settlement rule to new matches.
- **Important stale-spec warning:** earlier December 21 notes in `NATIVE_MIGRATION_STATUS.md` describe 10–100 million GM stakes/reward tiers. Those notes are superseded for new matches by the later points-only behavior and migration 042. Do not implement the old 10–100 million GM stake selector again.
- Online League's 25 million GM seasonal entry fee remains a separate rule; it is not an All Rank fee.

### VIP and Free

- Account login UI supports Email OTP and Google; account access tokens are refreshed through the native account lifecycle.
- VIP entitlement is server-backed and guarded in native access/runtime layers.
- Current music service comments and implementation distinguish the Free in-app Basic mode (limited to two tracks) from VIP background/external media-session privileges. Check the latest entitlement logic before modifying access.
- Do not reintroduce a client-controlled `isVip=true` entitlement.

### .Xsave and cloud

- External save import and cloud restore use strict KeeyX `.Xsave` validation. A legacy `73ml-save` JSON/GZIP payload merely renamed to `.Xsave` is not a valid external `.Xsave`.
- The exported container uses the `keeyx-career-save` envelope and `career.sourceSave`. Cloud validation checks envelope structure; schema 2 signature verification is enforced by the backend.
- Cloud save API is account-scoped and revisioned. Upload uses an expected revision; the coordinator protects against account/session changes and local saves changing during upload/restore.
- Preserve the distinction between strict external import/cloud restore and explicitly validated internal legacy-slot recovery. Never weaken external import rules to make an old file pass.
- The target backend migration chain includes `031_online_european_qualifications.sql`, `032_online_league_14_day_schedule.sql`, `033_online_player_extended_stats.sql`, `034_cloud_career_saves.sql`, and subsequent migrations through 044. There are two historical filenames beginning with 034; inspect the actual migration runner/history before changing schema order.

### PESDB / player data / asset handling

- Current native tree contains player database and PESDB-related classes; official competition roster selection is server-canonicalized.
- Club crests currently use `ClubCrests.java`, an ID-to-slug asset manifest, caching, and bounded downloads.
- Candidate asset-safety helpers on `KeeyX-AllRank-Standalone` are not present as separate target files: `ClubAssetGeneration.java`, `ClubImageValidation.java`, and `ClubSlugPolicy.java`. Review whether their stale-request protection, image dimension/host validation, and reserve-team slug handling are already covered before deciding to port them.

## 5. Music and UI request audit

### Already present in `KeeyX-Update`

- Mute button is wired to `MusicPlaybackService.setMuted()`; icon changes between volume and mute and uses a mute-specific color.
- Music floating-button size setting exists: 60–160%, plus a separate visible-area setting of 30–100%.
- Music volume slider, mute, floating +/- controls, and Android hardware volume keys use Android `STREAM_MUSIC` as the shared volume source (PHASE354). It affects system media volume, not ringer/notification volume.
- Audio routing is left to Android; output-device changes are observed, and unplugging a headset/Bluetooth route pauses playback to avoid unexpected speaker output.
- Native music panel includes local playlist management, Online list/search UI, queue separation for local and Online tracks, playback controls, equalizer, sleep timer, and floating panel/disc.
- Sleep timer fades the active MediaPlayer before pausing.
- Power action stops KeeyX music and closes the app surface. The process is intentionally not killed while the separate floating VolumeService remains active.
- Cassette/vinyl artwork animates during playback using a shared animation clock and display-frame invalidation.

### Still missing, incomplete, or not device-verified

- **Cassette slow spin-down:** native `KxMusicAnimationClock` freezes immediately when playback changes to stopped/paused. The legacy `baseline/legacy-hybrid/MusicService.java` `CassetteView.doFrame()` has a decelerating `rate`/angle model that continues until speed reaches zero. This is a useful source for a selective native port. Do not copy the whole legacy service.
- **Video/other-audio synchronization:** current native animation clock is driven by KeeyX `MusicPlaybackService` state. A common media-session source for other video/audio playback has not been confirmed.
- **2× sound-effect loudness:** no active native implementation of a 2× system-volume gain was confirmed. `AudioVolumePolicy` is a normal 0–100 player-volume mapping, and `MusicEqualizer` explicitly avoids fixed loudness gain. Treat sound-effect amplification as a separate requirement; do not mistake EQ boost for a guaranteed 2× output gain.
- **Telegram credit:** explicitly out of scope per the user's latest clarification. Do not add or recommend `t.me/KeeyX` in KeeyX Native.
- **Physical-device verification remains required** for hardware media keys, mute/unmute, speaker, Bluetooth/TWS and wired headset routing, track transitions, sleep fade, animation smoothness, and battery impact.
- Earlier editor-only requests (header/player placement, centered “Tambah pemain”, removing selected skill/sync descriptions, save popup/folder wording, move/remove warnings and bilingual “Hapus”) must be mapped to the correct native screen before changing code. The old uploaded HTML editor is not automatically the same implementation as this native repository.

## 6. Branch comparison results

Branch ancestry was compared against the audited `KeeyX-Update` head. Ancestry status alone does not prove feature equivalence; divergent branch commits require file-level review.

### Branch tips already contained in `KeeyX-Update`

These branch tips were ancestors of the target branch at audit time (0 unique commits relative to the target):
- `feature/music-artwork-theme-sync`
- `feature/pes18-cpk-toc-mapper`
- `fix/equalizer-bass-live-apply`
- `fix/music-animation-pause-sync`
- `fix/music-output-status-eq-audit`
- `fix/music-volume-artwork-accent`
- `integrate/music-equalizer-status-mainline`

Do not redo these branch changes without finding a regression or a specific missing behavior.

### Divergent branches — do not merge wholesale

- `feature/ml-index-ui`: 143 unique commits in its comparison. Current target already has the main native ML page classes and recent responsive/inbox work. Its diff spans many shared files; review specific remaining deltas, not a whole merge.
- `feature/email-cloud-sync`: 166 unique commits. Target already has Email OTP/Google login plus a newer strict, revisioned `.Xsave` cloud-save path. That branch's older `NativeCareerCloudSyncApi` JSON snapshot endpoint and `031_career_cloud_snapshots.sql` are absent. Its migration 031 conflicts with the target's existing `031_online_european_qualifications.sql`; its old cloud snapshot design must not be transplanted as-is.
- `KeeyX-AllRank-Standalone`: 99 unique commits. Current target has All Rank profile/leaderboard, official roster selection, strict `.Xsave`, and the points-only settlement path. A file-level review found useful, unported `ClubCrests` safeguards in that branch; see the selective findings below.
- `feature/online-music-keyboard-layout`: 95 unique commits. Current target already contains `EqPresets`, `MusicEqualizer`, sleep timer, native overlay/panel, and playback service. Compare any remaining UI/layout or runtime fixes one at a time.
- `chatgpt-access-check`: 3 unique commits were reviewed. The track-switch fix removes `LoudnessEnhancer` and fixed post-gain; current `MusicEqualizer` also has no `LoudnessEnhancer`. The branch's YouTube removal is present (current overlay has no YouTube/`ytBox` UI), and the current cassette artwork already uses `KEEYX` branding. No cherry-pick is needed from this branch.
- Other branches with unique histories include `feature/equalizer-on-off-polish`, `feature/manual-wallet-topup`, `fix/all-rank-gm-entry-atomic`, `fix/matchmaking-gm-settlement`, `fix/online-league-rollover-schedule`, `fix/online-league-wib-kickoff-slots`, `fix/player-rating-season-archive-mainline`, `fix/music-eq-dialog-layout-sync`, `fix/music-overlay-cassette-sync`, `fix/music-volume-system-sync`, `fix/nonvip-soundtrack-resume`, `feat/music-floating-notification-bar`, `integration/phase350-pes18-branch-consolidation`, `integration/phase351-native-equalizer`, `integration/phase352-keeyx-online-music-foundation`, and `integration/phase353-feature-consolidation`. Some concepts are already present in current code; review specific diffs before porting.

### File-level comparison results from this pass

- `fix/music-volume-system-sync` (5 unique commits): the shared Android `STREAM_MUSIC` behavior is already present on target. `MODIFY_AUDIO_SETTINGS` is in the manifest; the overlay slider reads `MusicPlaybackService.getVolumePercent()`, mute uses the system media stream, and floating +/- uses `AudioManager.adjustStreamVolume(STREAM_MUSIC)`. Do not reintroduce the old per-track internal gain model.
- `feature/equalizer-on-off-polish` / `integration/phase351-native-equalizer`: the current target already contains `EqPresets`, `MusicEqualizer`, TWS output handling, and the more developed current overlay. The branch's old circular vinyl/tonearm `KxCassetteView` is a different visual revision from the current rectangular cassette artwork; do not replace the current design wholesale.
- `fix/music-overlay-cassette-sync`: its older `KxMusicAnimationClock` uses a simple uptime-based phase and does not provide deceleration. It is not a solution for slow spin-down.
- `fix/nonvip-soundtrack-resume` (6 unique commits): that branch resumes an automatic Non-VIP background soundtrack and stores its track/position. Current target deliberately makes `KxBackgroundSoundtrack.start()` a safe stop/no-op for Free users; this branch conflicts with the current Free/VIP background-playback boundary. Do not port unless that product rule is explicitly changed.
- `ClubCrests` on `KeeyX-Update` already limits downloads to 4 MB, checks image MIME type, and rejects invalid/empty image dimensions. It does not have the branch's per-club generation token for stale async requests, strict redirect-host allowlisting, maximum decoded-image dimension/pixel bounds, or reserve-team slug policy. `KeeyX-AllRank-Standalone` adds `ClubAssetGeneration`, `ClubImageValidation`, and `ClubSlugPolicy` plus unit tests. These are promising selective ports, not a reason to merge the 99-commit branch.
- Legacy comparison: `baseline/legacy-hybrid/MusicService.java` `CassetteView.doFrame()` eases `rate` toward zero after playback is no longer wanted, continues advancing `deg` until the rate reaches zero, and only then stops frame callbacks. Native `KxMusicAnimationClock` currently freezes its phase immediately on pause/stop and `KxCassetteView` requests frames only while playing. The legacy deceleration behavior is therefore a genuine missing native behavior. Keep the current native artwork; port only the motion state machine.
- Native music animation follows KeeyX `MusicPlaybackService`; this pass did not confirm a shared controller for arbitrary external video/other-app audio. Do not claim that external media synchronization is implemented.
- The older fixed post-gain/LoudnessEnhancer approach was intentionally removed to address sudden volume jumps on track changes. It is not a safe substitute for the separate 2× in-game sound-effect requirement.

Technical Body v11 / FMDL / PES21 branches (phases 335–349 and related 3D baseline work) are a separate asset/animation investigation. Keep their evidence and conversion gates documented; do not claim asset validity or copy binary assets without validating skeleton, render-parent, weights, and conversion output.

## 7. Next work order

1. Selectively port and test the `ClubAssetGeneration`, `ClubImageValidation`, and `ClubSlugPolicy` safeguards from `KeeyX-AllRank-Standalone`; preserve current `ClubCrests` behavior and verify redirects, oversized images, stale responses, and reserve-team fallbacks.
2. Port the legacy cassette deceleration state machine into the native shared animation clock; keep it scoped to the current native cassette artwork and test playing → stopping → stopped and resume.
3. Define the separate 2× in-game sound-effect requirement at the actual effect-output layer; do not use fixed music post-gain. Test speaker, Bluetooth/TWS, and wired headset routes on real devices.
4. Finish remaining file-level branch reviews, prioritizing `feature/ml-index-ui` and `feature/email-cloud-sync`; preserve current strict `.Xsave`, Online League, and points-only All Rank contracts.
5. Complete screen-by-screen legacy/native parity review for player/editor, header/stat bar, save dialogs, skills, and Master League interactions.
6. Refresh stale status documents so there is one current checklist; preserve historical decisions but mark superseded All Rank GM stake notes as superseded by migration 042.
7. Run backend tests, PostgreSQL clean-install migration tests, native unit tests, APK build, then real-device regression before a release/merge decision.

## 8. Resume instruction

For a new ChatGPT session/account, continue from this repository and branch, verify the live head and CI first, then read this file and the current changelog/status docs:

**“Lanjutkan KeeyX dari checkpoint terakhir di `keeyx666/Native-Project`, branch `KeeyX-Update`. Jangan sentuh `main`. Cocokkan perubahan dengan branch lain dan legacy sebelum mengerjakan ulang.”**
