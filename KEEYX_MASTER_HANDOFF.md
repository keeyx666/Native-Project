## 0A. PHASE401 — full XYZ Face ASK rest-offset audit — 25 December 2026

- Integrated the Phase401 ASK parser from `KeeyX-Claude` into `KeeyX-Update`; the parser only reads the two exact hash-pinned Face ASK v2 files, checks size before bounded read, verifies version/name/parent/pointer ranges, and hashes auxiliary regions without guessing their semantic type.
- The bounded source restore workflow now runs Phase401 only after all 184 Phase399-pinned DT13 Face payloads pass stored and decoded hash verification.
- Target run [51790886620 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51790886620): 52 tests passed; 181 GANI + 2 ASK + 1 FRIG restored; 184/184 decoded payload hashes matched; 2,464,014 decoded bytes; Phase401 emitted 31 rows, 28 equal XYZ vectors and exactly 3 lower-lip differences.
- Differences (render minus animation, source units): `skf_lip_b_l` 0.161983313, `skf_lip_b_r` 0.161983321, `skf_lip_b_c` 0.178907327. Each has `delta_z=0`. Keep variants separate; do not average or substitute.
- Artifact ID `17849967957`, size 1,975,146 bytes, ZIP SHA-256 `736f7700c21d78d6af90326e36533cb0fbd0b970115513b73624d0d8145e94e4`; contains the bounded 184 source payloads, manifest and Phase401 JSON/CSV. The downloaded CPK itself is excluded.
- Still OPEN: auxiliary rotation/quaternion decoding, full 3D orientation, bind matrices, coordinate basis/units, Face MODEL→ASK bind equivalence, renderer parent equivalence, original 100117 posed face mesh validation, runtime timing and production approval.
- Current integration implementation checkpoint before documentation-only commits: `d589fdf11306eaf2aa586295941e139517d80bb7`. Check live HEAD and CI when resuming.

## 0. PHASE400 dual-branch hardening — 25 December 2026

- Integration branch: `KeeyX-Update`; do not work on `main`. Baseline `main` remains `bdd0a09a88b1a693df15076ee48631c45f6a3367`.
- Selectively integrated the current PES18 Face-Hair/Phase400 work from `KeeyX-Claude` and `KeeyX-PES-New`; no wholesale branch merge or cherry-pick of divergent histories.
- Restored the four Phase399 source evidence files needed by Phase400: complete 376-entry DT13 inventory, 181-clip decoded GANI hash summary, FRIG→ASK map, and Face validation summary.
- Mapper now includes `hair_d_x360.model` for the LOD audit; Phase400 Face-Hair CI runs on this branch.
- Hardened the DT13 source extractor: exact DT13 archive size/SHA-256, exact pinned TOC metadata and offsets, no overlapping payload ranges, strict safe-path/name allowlist, per-entry 2 MiB cap, aggregate 4 MiB cap, and independent decoded payload hash/size comparison for all 184 selected files.
- Source restore CI run **51790015524 — SUCCESS**. Verified 181 GANI + 2 ASK + 1 FRIG; 184/184 decoded payload hashes matched Phase399 evidence; total decoded bytes 2,464,014. Artifact ID `17849873153`, SHA-256 `171e54a3c46d4da7d52deba752c95ec9d47515a140920f8397eff3fbac60acf8`.
- Face-Hair hierarchy audit now rejects duplicate palette names, malformed/duplicate body.skl indices, invalid parents, cycles in any skeleton chain, and active-weight names outside the MODEL palette. WESYS decode is output-bounded and does not call an unbounded flush.
- Phase400 crosswalk now validates all 59 unique channel IDs, 32 unit IDs, one-to-one unit↔ASK mapping, expected explicit unit order, type-ID/type/component consistency, parent-name/index consistency, ASK acyclicity, player 100117 Face source identity, and Phase399 CPK/ASK/FRIG hash pins.
- Exact-name crosswalk remains evidence only: 29/31 ASK names; 2 ASK-only names; 2 Face-only weighted bones; 7 body anchors; RIG_ROOT is separate. Bind transforms, renderer parent equivalence, actual mesh deformation, animation timing, and production asset approval remain blocked.
- Latest implementation checkpoint: `d589fdf11306eaf2aa586295941e139517d80bb7`. Native unit tests run `51790886617` on this source checkpoint: **SUCCESS** — JVM tests, PESDB Release Data Pack tests, Debug APK compile, cloud `.Xsave` backend validation, backend syntax and All Rank leaderboard contract tests all passed. Documentation-only commits have since advanced the branch tip; check live HEAD before continuing. Physical-device/model-render verification is not claimed.

## 1. Repository and working checkpoint
# KEEYX MASTER HANDOFF

> Last audited: 2026-12-25 (Asia/Jakarta)  
> Purpose: continue KeeyX Native from the current verified GitHub checkpoint without repeating completed work.

## 1. Repository and working checkpoint

# KeeyX Native — Checkpoint 24 Desember 2026: X Universe portal + portrait binding

- Repository: `keeyx666/Native-Project`; branch kerja `KeeyX-Update`. **Jangan ubah `main`.**
- Source checkpoint: `4b4f05dfdf628958f8379686488bebca1f70d4cc`.
- Branch comparison: **1,426 ahead, 0 behind**; baseline `main` tetap `bdd0a09a88b1a693df15076ee48631c45f6a3367`.
- **Build KeeyX #827 — SUCCESS**: run `51501782909`. Unit test, Release APK build, signature/R8 verification, dan artifact upload lulus.
- **Native unit tests #2347 — SUCCESS**: run `51501782844`. JVM tests, Debug APK compile, cloud `.Xsave` validation, backend syntax, dan All Rank contract tests lulus.
- Release diagnostics artifact: `17733054437` (`KeeyX-1.0.0-release-diagnostics`, 62,844,448 bytes; ZIP digest `6ae3794a327031a9a1a0efa59ec5df3fc5a158c1ae98fda0e281042e65cbd26e`).
- APK `KeeyX-1.0.0.apk`: 73,880,916 bytes; SHA-256 `8068f571df40e82dec1b097f4dafc65e36bad308fe4efe2e7efbbfeb8e003608`. Hash cocok dengan `SHA256SUMS.txt` pada artifact. Local file: `/mnt/data/KeeyX_Build_827/KeeyX-1.0.0.apk`.

## UI X Universe
- Main shell now exposes **one clearly labelled X Universe entry button** beside the KeeyX wordmark. The wordmark itself no longer silently opens the world selector.
- X Universe opens exactly three choices: **X Legacy**, **X League**, and **X Majesty**. The selector has a premium, orientation-adaptive portal layout and three distinct accent identities; there are no extra modes.
- Main home no longer has a direct Master League quick tile. That shortcut is replaced with Susunan XI, keeping entry to the three worlds centralized through X Universe.
- X League and X Majesty have independent headers and no main-shell header/dock. X Legacy continues to use its separate Master League chrome.
- Main shell retains its offline navigation; League/Majesty each return to X Universe through Ganti Dunia/back navigation.

## Pemain / asset boundary
- `GameScreens.avatar()` now passes the verified mapped PESDB provider card ID from `NativeCareerRepository.pesdbCardId()` to `PlayerPhotoView` before loading the internal card ID. This activates the existing local/Data Pack/opt-in automatic photo resolution path where a provider mapping exists.
- If no verified `_pesdb_card_id` or local photo exists, the current avatar remains the branded fallback silhouette. Do not claim every roster player has a real portrait yet.
- Match 3D is still not production-real: `keeyx_native_match.glb` remains the procedural blockout; the player registry still leaves individual `model_id` unset and marks shared model references as pending position/identity validation. A valid real model requires verified PES mesh, rig hierarchy, inverse binds, weights and animation compatibility. Do not replace with an unverified GLB or call it PES-integrated.
- No physical-device visual test has been performed for the X Universe portal or player portraits. CI verifies compilation/tests/package/signature, not screenshot fidelity or actual network photo availability.



- Repository: https://github.com/keeyx666/Native-Project
- Working branch: `KeeyX-Update`.
- **Never work on or push to `main`.** Implementation, tests, and handoff updates stay on `KeeyX-Update`.
- Latest fully CI-verified source checkpoint: `1f19948a0db71943d5f5e1ab3e6ba38cde58999e` (Build KeeyX #813 **SUCCESS** and Native unit tests #2330 **SUCCESS**).
- Current source checkpoint at handoff: `1f19948a0db71943d5f5e1ab3e6ba38cde58999e`; documentation updates may advance the branch tip without changing source.
- Initial CI found a missing `ImageView` import in the welcome screen; it was fixed in the current code HEAD and the full Release build, signature verification, native tests and Debug compile then passed.
- UI redesign scope now also includes Music artwork/cassette stage and synchronized model selection, a unified Controls settings entry, improved Volume appearance modes, adaptive Splash lockup for portrait/landscape, and responsive Dana/Coach/Transfer/Finance layouts. Latest Release and Native CI runs pass.
- Implementation commits for this screenshot fix:
  - `161721a7c74c279e48e46a0baf8a4edc8df8ec9b` — selected club must have 30 official source players; incomplete opponent squads are completed with KeeyX players rather than blocking the league.
  - `3a81a9851c14ad7d62a5323c0bd825d140e292fc` — identify official source saves before starting; distinguish no-source/generated saves from valid official sources and clarify the new-career UI.
  - `a85dcce07fab7125a9ccf486ad8e1d1ce07c11a1` — an official source must contain a non-empty player catalog and must not carry the generated-roster marker.
- Related earlier UI/account/splash commits in the current work cycle:
  - `ad42cfefd9c6122cd062c06eb377f0b220756573` — cinematic stadium splash and initial native navigation alignment with the index reference.
  - `81268789c94323ab836dfbec3258ca84b71b2d4e` — normalize legacy `money` navigation ID and player section routing.
  - `43b8fe3ab233179be518faa32c855dfa77bf8550` — refresh Online sessions on worker threads; show verified account/VIP state.
  - `215e5f992fa4b1c59a04b0bb56ad475217c47712` — refresh credentials for Online Rank season filter.
- `main` head: `bdd0a09a88b1a693df15076ee48631c45f6a3367` (unchanged).
- Latest branch comparison: `KeeyX-Update` is 1381 commits ahead of `main`, 0 behind. `main` was not changed.
- Latest verified CI, both **SUCCESS** on code checkpoint `a85dcce07fab7125a9ccf486ad8e1d1ce07c11a1`:
  - Native unit tests #2260 — https://github.com/keeyx666/Native-Project/actions/runs/51486184591. JVM tests, Debug APK compilation, strict cloud `.Xsave` validation, backend syntax, and All Rank leaderboard contract tests all passed.
  - Build KeeyX #758 — https://github.com/keeyx666/Native-Project/actions/runs/51486184600. Unit tests, signed Release APK build, APK signature verification, R8 mapping, and artifact upload all passed.
- Release diagnostics artifact ID `17727209038`, archive size 62,828,230 bytes, digest `sha256:52274aa866746e6bcfa97b72dbd109ee0b14d16e880d3060f510f9f21d972b5a`; native unit-test report artifact ID `17726733233`. Both expire 2027-03-24.
- APK `KeeyX-1.0.0.apk` from run #758: 73,864,532 bytes; SHA-256 `da2c0cf70765072ad0c946090d732dd9e6e5a2cfe5ee476ef7ce1278f084371a`. It matches the internal `SHA256SUMS.txt`; the Release workflow's apksigner verification passed.
- Redesigned UI APK `KeeyX-1.0.0.apk` from Build KeeyX #785: SHA-256 `a48c96ea30af015e5ba3e81e69655a82d5252ef4d903da99ebfa3de8419caf8f`; Release apksigner verification passed (APK Signature Scheme v2). R8 mapping SHA-256 `fe488371b9530e0a48ddb3add703a490e9018c217075db57e2592b53b17b9249`.
- Build #785 diagnostics artifact ID `17729719564` (62,825,776 bytes; ZIP digest `sha256:0f141d36a5bceff267abf3eec9839ba055a8d94c34275b3711ac150150e4a04f`); Native test report artifact ID `17730695610` (141,122 bytes; ZIP digest `sha256:40b73c93daf45e2bf12b5631bd39710bf7e474569e0e392ee46202049f01025d`).
- New-career roster behavior (fix for the Deportivo Alavés 0/30 error when another club is selected):
  - Official-source mode requires 30 real source players for the **selected club**, not 30 for every opponent in the league.
  - Other clubs use source players where present; missing squad slots are filled with KeeyX-generated players so the season schedule can still be created.
  - If any squad players were synthesized, `iml_world_v1.keeyx_generated` is true and `keeyx_mixed_rosters` records mixed provenance; this save must not be reused as a fully official roster source.
  - A source save is official only if `iml_world_v1.players` is non-empty and the world is not marked generated. With no valid source, the UI offers opening a real `.Xsave` or explicitly starting with fictional KeeyX squads.
  - Regression tests cover missing opponent rosters, selected-club underfilled roster rejection, mixed-roster provenance, and empty/generated source rejection.
- UI/reference alignment:
  - `source-reference/index.html` remains the visual/behavioral reference. Native bottom navigation uses `home`, `players`, `money`, `coach`, and `hist`; `money` canonically maps to native `finance`.
  - Legacy shortcuts route to their corresponding native pages.
  - Account state uses refresh-token identity; Online API requests refresh access tokens on background workers; VIP status reflects verified entitlement.
  - The native splash reuses the stadium WebP from the reference with camera push, floodlight beams, vignette, glass wordmark plate, and a 4.5-second intro.
- Important remaining validation:
  - APK is CI-verified, but physical Android verification is still needed for the roster-choice flow, splash rendering, button touch targets, cutouts, and portrait/landscape layout.
  - Backend login/Online still depends on correctly configured HTTPS server/provider credentials.
  - Manual top-up remains deferred to the final phase, as previously requested.
  - Production PES18 mesh/rig integration is not complete; the Filament match player remains a procedural blockout. Tattoo/accessory rendering, audio routing, and device-level replay/performance checks remain open.
  - Do not claim production PES18 player assets are complete until mesh, rig, skinning, and device rendering have passed their evidence gates.

## 1A. Music UI and synchronization update — 2026-12-24

- `source-reference/index.html` is still read-only. Native `KxMusicOverlay` now follows the reference panel sequence: header/Now Playing, timeline, transport controls, volume/mute, then playlist. The large in-panel artwork hero and default top navigation strip are removed from the main player surface.
- The header exposes Settings and a toggleable Favorites/Playlist control. Online search/list, sleep timer, lyrics toggle, equalizer, model selection, and other native features remain reachable through playlist controls or Music Settings; lyrics are shown only when enabled and available.
- The mini floating Play/Pause action in `MainActivity` now reads `MusicPlaybackService.isPlaying()` rather than cached `ui_state`, matching the icon's actual MediaPlayer state.
- `MainActivity` subscribes to playback-state notifications while resumed and unregisters on pause/destroy, so the floating UI refreshes immediately on service state transitions while the slower periodic poll remains a fallback.
- `KxMusicBubble` refreshes every 250 ms while its panel is open, reducing progress-bar lag; idle polling remains slow to conserve battery.
- Optional artwork rendering in `KxMusicOverlay` is null-safe so an absent thumbnail view cannot interrupt the remainder of playback UI synchronization.
- Cross-app arbitrary audio/video session synchronization remains a separate privacy-gated feature; do not add Notification Listener access without explicit user approval.
- CI/Gradle and physical-device verification for these latest changes are pending. Do not present the new code as release-verified until workflow success and device checks.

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
- Club crests use `ClubCrests.java`, an ID-to-slug asset manifest, caching, and bounded downloads.
- The safeguards from `KeeyX-AllRank-Standalone` are now selectively integrated through `ClubAssetGeneration.java`, `ClubImageValidation.java`, and `ClubSlugPolicy.java`: stale async requests cannot publish over newer results, redirected image URLs are restricted to HTTPS FootyLogos hosts, image files/dimensions are bounded, and reserve teams do not inherit automatic first-team slugs.

## 5. Audio follow-up audit (2026-12-23)

- The current `AudioVolumePolicy` is consumed by `MusicPlaybackService` for music-player gain and audio-focus ducking. The active music service deliberately keeps MediaPlayer at unity gain and uses Android `STREAM_MUSIC` as the single volume authority. Do not implement the requested 2× game sound-effect gain by changing this policy or the music service; that would affect music as well.
- The current native source tree has no `res/raw` sound-effect assets and no identified `SoundPool`/`AudioTrack` game-effect playback layer. The 2× SFX requirement is therefore **not yet implementable at the correct output layer**. First locate or introduce the actual effect asset/playback pipeline, then apply a dedicated per-effect gain policy with clipping protection and tests. Verify speaker, Bluetooth/TWS, and wired output on physical devices; do not promise a literal acoustic 2× because Android routing, device DSP, and headroom vary.
- KeeyX has an explicit opt-in `ExternalMediaSessionListener` service. After the user grants Android Notification Access, it observes playback state from other apps' active MediaSessions (not notification contents), then calls `KxMusicAnimationClock.setExternalAudioActive`. The one-time prompt explains the permission's purpose and privacy scope. Cassette motion coasts down while an external session is active and can resume when it stops. This only detects apps that publish a MediaSession; do not claim universal detection for every audio/video source. Never silently add or request this access.
- No code changes were made for these two follow-up items in this audit; this is an architecture/permission gate, not a completed implementation.

## 5. Music and UI request audit

### Already present in `KeeyX-Update`

- Mute button is wired to `MusicPlaybackService.setMuted()`; icon changes between volume and mute and uses a mute-specific color.
- Music floating-button size setting exists: 60–160%, plus a separate visible-area setting of 30–100%.
- Music volume slider, mute, floating +/- controls, and Android hardware volume keys use Android `STREAM_MUSIC` as the shared volume source (PHASE354). It affects system media volume, not ringer/notification volume.
- Audio routing is left to Android; output-device changes are observed, and unplugging a headset/Bluetooth route pauses playback to avoid unexpected speaker output.
- Native music panel includes local playlist management, Online list/search UI, queue separation for local and Online tracks, playback controls, equalizer, sleep timer, and floating panel/disc.
- Sleep timer fades the active MediaPlayer before pausing.
- Power action stops KeeyX music and closes the app surface. The process is intentionally not killed while the separate floating VolumeService remains active.
- Cassette/vinyl artwork uses a shared animation clock. Pause/stop now eases the shared reel speed down to zero, preserving the final angle instead of freezing or snapping to zero; panel, bubble, and player-model views continue frame callbacks during coast-down.
- Club crest loading now uses per-club generation tokens, atomic cache writes, HTTPS redirect-host validation, 4 MB file limits, 8192 px / 32 MP dimension limits, and reserve-team slug policy.

### Still missing, incomplete, or not device-verified

- **Video/other-audio synchronization:** the shared native animation clock is still driven by KeeyX `MusicPlaybackService` state. A common media-session source for arbitrary video or other-app audio playback has not been implemented or confirmed.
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
- `KeeyX-AllRank-Standalone`: 99 unique commits. Current target has All Rank profile/leaderboard, official roster selection, strict `.Xsave`, and the points-only settlement path. Its useful crest-loading safeguards were selectively ported; do not merge the branch wholesale.
- `feature/online-music-keyboard-layout`: 95 unique commits. Current target already contains `EqPresets`, `MusicEqualizer`, sleep timer, native overlay/panel, and playback service. Compare any remaining UI/layout or runtime fixes one at a time.
- `chatgpt-access-check`: 3 unique commits were reviewed. The track-switch fix removes `LoudnessEnhancer` and fixed post-gain; current `MusicEqualizer` also has no `LoudnessEnhancer`. The branch's YouTube removal is present (current overlay has no YouTube/`ytBox` UI), and the current cassette artwork already uses `KEEYX` branding. No cherry-pick is needed from this branch.
- Other branches with unique histories include `feature/equalizer-on-off-polish`, `feature/manual-wallet-topup`, `fix/all-rank-gm-entry-atomic`, `fix/matchmaking-gm-settlement`, `fix/online-league-rollover-schedule`, `fix/online-league-wib-kickoff-slots`, `fix/player-rating-season-archive-mainline`, `fix/music-eq-dialog-layout-sync`, `fix/music-overlay-cassette-sync`, `fix/music-volume-system-sync`, `fix/nonvip-soundtrack-resume`, `feat/music-floating-notification-bar`, `integration/phase350-pes18-branch-consolidation`, `integration/phase351-native-equalizer`, `integration/phase352-keeyx-online-music-foundation`, and `integration/phase353-feature-consolidation`. Some concepts are already present in current code; review specific diffs before porting.

### File-level comparison results from this pass

- `fix/music-volume-system-sync` (5 unique commits): the shared Android `STREAM_MUSIC` behavior is already present on target. `MODIFY_AUDIO_SETTINGS` is in the manifest; the overlay slider reads `MusicPlaybackService.getVolumePercent()`, mute uses the system media stream, and floating +/- uses `AudioManager.adjustStreamVolume(STREAM_MUSIC)`. Do not reintroduce the old per-track internal gain model.
- `feature/equalizer-on-off-polish` / `integration/phase351-native-equalizer`: the current target already contains `EqPresets`, `MusicEqualizer`, TWS output handling, and the more developed current overlay. The branch's old circular vinyl/tonearm `KxCassetteView` is a different visual revision from the current rectangular cassette artwork; do not replace the current design wholesale.
- `fix/music-overlay-cassette-sync`: its older `KxMusicAnimationClock` uses a simple uptime-based phase and does not provide deceleration. It is not a solution for slow spin-down.
- `fix/nonvip-soundtrack-resume` (6 unique commits): that branch resumes an automatic Non-VIP background soundtrack and stores its track/position. Current target deliberately makes `KxBackgroundSoundtrack.start()` a safe stop/no-op for Free users; this branch conflicts with the current Free/VIP background-playback boundary. Do not port unless that product rule is explicitly changed.
- `ClubCrests` already had a 4 MB download cap and MIME check. The selective port now adds per-club generation tokens, stale-result rejection, atomic generation-checked cache writes, HTTPS redirect-host allowlisting, maximum image dimension/pixel bounds, and reserve-team slug policy. Unit tests cover generation invalidation, URL/bounds validation, and reserve-team detection.
- Legacy comparison: `baseline/legacy-hybrid/MusicService.java` `CassetteView.doFrame()` eases `rate` toward zero after playback is no longer wanted and keeps advancing `deg` until speed reaches zero. This behavior is now selectively implemented in native `KxMusicAnimationClock.State` using the legacy easing constants, with the final angle retained after stop. Native tests cover coast-down, stopped stability, and resume. Keep the current native artwork; do not copy the legacy service wholesale.
- Native music animation follows `MusicPlaybackService`; external-session state is additionally observed through the opt-in `ExternalMediaSessionListener` when Notification Access is granted. The clock transition has JVM coverage in `KxMusicAnimationClockTest`; physical-device/player compatibility still requires verification.
- The older fixed post-gain/LoudnessEnhancer approach was intentionally removed to address sudden volume jumps on track changes. It is not a safe substitute for the separate 2× in-game sound-effect requirement.

Technical Body v11 / FMDL / PES21 branches (phases 335–349 and related 3D baseline work) are a separate asset/animation investigation. Keep their evidence and conversion gates documented; do not claim asset validity or copy binary assets without validating skeleton, render-parent, weights, and conversion output.

## 7. Next work order

1. Verify cassette coast-down, external-session transitions, battery impact and smoothness on physical devices. Confirm supported external apps publish MediaSessions; apps without a session are not observable by this integration.
2. Define the separate 2× in-game sound-effect requirement at the actual effect-output layer; do not use fixed music post-gain. Test speaker, Bluetooth/TWS, and wired headset routes on real devices.
3. Finish remaining file-level branch reviews, prioritizing `feature/ml-index-ui` and `feature/email-cloud-sync`; preserve current strict `.Xsave`, Online League, and points-only All Rank contracts.
4. Complete screen-by-screen legacy/native parity review for player/editor, header/stat bar, save dialogs, skills, and Master League interactions.
5. Refresh stale status documents so there is one current checklist; preserve historical decisions but mark superseded All Rank GM stake notes as superseded by migration 042.
6. Complete the current separate native unit-test workflow, backend migration validation, and real-device regression before a release/merge decision.

## 8. Resume instruction

For a new ChatGPT session/account, continue from this repository and branch, verify the live head and CI first, then read this file and the current changelog/status docs:

**“Lanjutkan KeeyX dari checkpoint terakhir di `keeyx666/Native-Project`, branch `KeeyX-Update`. Jangan sentuh `main`. Cocokkan perubahan dengan branch lain dan legacy sebelum mengerjakan ulang.”**

## 9. Replay/editor follow-up audit — 2026-12-24

- Replay playback now uses the testable `MatchReplayTimeline` state machine. Reaching the final frame pauses playback; pressing Play from the end restarts at frame zero; seeking and intermediate pause/resume retain their positions. End-of-playback updates the UI label, and the surface pauses when detached.
- Recorder event handling treats the first snapshot as baseline. The initial `PlayMatch.event = "Sepak mula"` and `goalSeq = 0` are not falsely inserted into the event list. Later event/goal changes are recorded once, with a `Gol!` fallback when a goal sequence changes without a non-empty event caption.
- CI tests cover the timeline and recorder regression. Native Unit Tests #2242 and Build KeeyX #743 passed on the latest code checkpoint.
- Appearance edits are read from the career player's `.Xsave` row when MatchDay constructs its MatchPlayerProfile, so kit colors, boots, hair, sleeve, socks, and motion style flow into simulation snapshots/replay. Tattoo and accessory selections are currently persisted as metadata but are not yet rendered on the Filament match player.
- **Not production complete:** the match GLB is still a procedural blockout, not a validated PES18 player mesh/rig. Historical PES18 probes did not establish a production-ready torso, rig hierarchy/inverse binds, skin weights, and compatible animation. Do not label this as PES18 asset integration.
- Real Android-device verification remains outstanding for actual 3D replay frame pacing, orientation/layout, battery/thermal load, and full editor visuals. CI proves compilation/tests only.
- The separate 2× game SFX pipeline and cross-app media-session synchronization remain unresolved architectural items described in the audio audit above; do not silently add Notification Listener access or route SFX changes through the music gain policy.


## 10. Latest checkpoint — music overlay UI and playback synchronization (2026-12-24)

- Latest code commit before this documentation update: `78733aeb4bf531b2c712f0bcd3092ce252d1fcb8`; current working branch remains `KeeyX-Update`. `main` remains `bdd0a09a88b1a693df15076ee48631c45f6a3367`.
- Work completed:
  - Native music overlay layout aligned to `source-reference/index.html`: Now Playing row, full-width seek timeline, transport controls, volume/mute, then playlist. The oversized artwork hero and tab strip were removed from the primary panel flow; settings and favorites remain available from the header.
  - Artwork thumbnail is optional. A null thumbnail view can no longer throw before title, play/pause, progress, lyrics, and playlist refresh.
  - Seek synchronization is optimistic but bounded: the requested target remains the visible/persisted position until `MediaPlayer.onSeekComplete` confirms completion; release clears pending seek state. Pure policy tests cover pending display and duration bounds.
  - The standalone panel opened from the floating disc now stays subscribed to playback updates even when its disc is not attached. Polling is gated by panel/Activity lifecycle.
- Relevant commits: `951d5534ef65ab9b30ddd5b1a3c01a9e471333f9` (index parity); `6f4b81dbfe0cb965d9052e7f3b5af83fc8565494` (null-safe refresh); `0859ad9a3347bca7f6ad6d633b78049d7179c364` (async seek state); `84f7e45ea2b7e39d9605aa1ff005839e52cecd60` / `acbc46bceeb083d0913c108d823caea1539a1cda` (seek policy/tests); `78733aeb4bf531b2c712f0bcd3092ce252d1fcb8` (standalone panel lifecycle).
- Build KeeyX run `51490889145`: **SUCCESS** — release APK build, signer verification, R8 mapping, and artifact upload.
- Release diagnostics artifact `17729072811`; ZIP size 62,825,410 bytes; digest `sha256:290f3d6e518a5463db554ef26711bc24afeb4c4009af6ff8b78e43a54c019169`. Extracted APK is 73,864,532 bytes with SHA-256 `d953d148e62dc2cc205e398a6b7af7c82758ccc02dec77e41ef5fa19c63ab334`; internal manifest match verified. Current local APK: `/mnt/data/KeeyX_Release_MusicUI/KeeyX-1.0.0.apk`.
- Native unit tests run `51490889251`: **SUCCESS** — JVM tests, Debug APK compilation, cloud `.Xsave` validation, backend syntax and All Rank leaderboard contract checks all passed.
- Still required: install the latest APK on a physical Android device and compare actual panel/artwork, portrait/landscape Splash, controls overlays, play/pause, seeking, coast-down and external MediaSession transitions. Notification Access remains an explicit user opt-in; external apps without a MediaSession cannot be detected.
- Resume in a new chat with: **“Lanjutkan KeeyX Native dari checkpoint terbaru. Baca STATUS_CHECKPOINT.md bagian teratas dan KEEYX_MASTER_HANDOFF.md bagian 10. Lanjut review serta validasi APK musik UI pada perangkat Android. Kerja hanya di KeeyX-Update; jangan sentuh main.”**


## 11. Latest UI audit checkpoint — 2026-12-24

- Source checkpoint: `1f19948a0db71943d5f5e1ab3e6ba38cde58999e`. Build KeeyX #813 / run `51497525970`: **SUCCESS**. Native unit tests #2330 / run `51497525969`: **SUCCESS**.
- Release diagnostics artifact `17732176927`; APK SHA-256 `2b8256ada92015ebf2b7b4e95b86ee95bf4601789d201643f7dc2e036472fad7` (73,864,532 bytes); APK Signature Scheme v2 verified true. The APK was downloaded and checked against `SHA256SUMS.txt`.
- Music panel now creates and attaches the album-art/player stage in its actual view hierarchy. The stage swaps between `KxCassetteView` and other selected visual models; the model picker is available inside the player panel and in Pengaturan. All unset preference fallbacks use `cassette`, so refresh no longer flips the model back to Vinyl. In-app overlay and outside-app bubble use the same saved model and track artwork snapshot.
- Floating controls are accessible through Pengaturan → Kontrol. Music and Volume settings refresh selection state after model/shape/color changes. Volume theme-follow and artwork-follow modes are distinct; unnecessary album polling in app/custom modes was removed.
- Splash layout calculates portrait/landscape geometry separately, includes the real KeeyX launcher artwork, moves progress/skip placement with the aspect ratio, and reacquires stadium artwork after orientation detach/reattach.
- Career Dana and Coach pages use paired cards in landscape and stacked cards in portrait. Transfer and Finance use two-column landscape groupings with the original portrait order retained. Section views are detached before reparenting to avoid Android's existing-parent exception.
- External media support is now present via the opt-in `ExternalMediaSessionListener`: external playback-state callbacks drive cassette clock coast-down/resume. It requires Notification Access, explains the permission, ignores KeeyX's own MediaSession, and cannot detect apps that do not publish Android MediaSessions.
- Not verified on a physical Android device yet. CI confirms compilation/tests/package/signature, not actual visual fidelity, device-specific cutout behavior, all third-party MediaSession implementations, or battery use.



## 12. Latest PES2018 face animation and player 100117 evidence checkpoint — 2026-12-25

- Repository `keeyx666/Native-Project`; work branch `KeeyX-Update` only. Never modify, checkout, or merge `main`; confirmed main SHA is `bdd0a09a88b1a693df15076ee48631c45f6a3367`. Latest tested HEAD `a864c275f8b9aad5b0a09c41b984330770909a0e`.
- PHASE400/401/402 source run #22 / `51799670408`: **SUCCESS** on latest tested HEAD; artifact `17853764397`. All184 selected payload hashes restored/verified, including181 Face GANI clips; PHASE401 compares all31 XYZ offsets; PHASE402 has181/181 clip rows reconciled, 10,679 streams and204,080 keys. 9,893 half-float non-finite components are null with explicit raw/status/offset evidence across760 patterns. Historical PHASE399 count remains preserved and explained.
- PHASE403 face audit run #35 / `51799670678`: **SUCCESS**; artifact `17853854008`, digest `4a6bc37f7e0c657395704ae0d59ea9ee5c4493c7157f71f1d2bb1cf3cfb083f8`. Source player100117 `face_high_x360.model` wrapper SHA `c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29`; decoded MODEL SHA `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7`. 38 palette/matrix records, four skinned meshes, 2,178 vertices /3,998 triangles, bone groups33/9/9/8. Actual weight/index streams resolve; weights remain within (10^{-4}) of one.
- Candidate-only CPU rest-pose diagnostic: one model accepted, zero rejected; 43 candidate nodes; maximum actual weighted vertex drift (2.036350689849087 \times 10^{-6}). The hierarchy comes from other player samples/reference and globals are constructed using inverses of the same FACE matrices. This is algebraic consistency only, not independent bind or runtime deformation proof.
- Seven same-name MODEL/body.skl matrix comparisons: zero exact or within (10^{-5}); maximum absolute difference3.24069805. The Face palette misses `sk_belly` ancestor. ASK crosswalk:29 exact joins,2 ASK-only unmatched,2 Face-only palette entries without ASK track,7 body-skeleton name anchors. `skf_head/sk_head`, `NMdriverB`, full matrix space, render parents and animation timing remain unresolved.
- Native CI #3459 / run `51799670455`: **SUCCESS** on tested HEAD `a864c275...`; JVM, PESDB, Debug APK, .Xsave, backend syntax and All Rank contract checks passed.
- Production gates stay closed: renderer parent equivalence, full bind transform space, engine basis/orientation, true animated runtime deformation, timing and production approval are all **NOT VERIFIED**.
- Read Phase402 and Phase403 documents before continuing. Resume with independent player100117 render-parent/helper/bind-space evidence and runtime reference-pose comparison. Do not repeat PHASE396–403 completed work; do not touch `main`.

