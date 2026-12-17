# KeeyX Native — Checkpoint 13 Desember 2026

## Build entry
GitHub Actions workflow aktif: `.github/workflows/build-native.yml` (ada di zip ini).
Jalankan melalui Actions → Build KeeyX Native APK. Hasil artefak diberi nama `KeeyX.apk`.

## Yang sudah ada di source Android Native
- Activity dan Android Views tanpa WebView/Capacitor di `app/src/main`.
- Impor/ekspor `.imlsave` melalui Android Storage Access Framework.
- Repository data Native untuk pemain, skuad, rencana karier, klub/liga, keuangan, transfer, dan kontrak.
- Layar Native awal untuk save manager, daftar/edit dasar pemain, skuad, klub/liga, keuangan, pasar transfer, dan ringkasan kontrak.

## Yang belum selesai
Ini **bukan rilis final dan belum 100% feature parity**. Audio/kaset, pengaturan, tema, bahasa, VIP/PRO, editor pemain lengkap, transaksi transfer/kontrak, dan kesetaraan UI/animasi masih perlu dipindahkan dan diuji.
Belum ada klaim build berhasil atau uji perangkat: lingkungan kerja ini tidak menyediakan Gradle/Android SDK.

## Keamanan dan workflow
- Keystore debug tidak disertakan.
- Workflow lama berbasis Capacitor dipindahkan ke `docs/legacy-workflows/` agar tidak keliru dijalankan untuk APK Native.
- Workflow kode PRO lama disimpan sebagai arsip; pastikan private key hanya berada di GitHub Actions Secrets dan jangan pernah commit file private key.
- `index.html` dipertahankan sebagai baseline referensi, bukan sebagai UI APK Native.

## Phase 60 update
- Master League season summary now includes a native cumulative-points trend chart and season club records (single-match goals, biggest win/defeat, unbeaten run).
- Data is read from existing played fixtures only; save schema remains unchanged.
- ZIP integrity checked. Android Gradle build/device validation still pending.

## Phase 61 update
- Schedule screen now includes a compact native season agenda summary (current round, played fixtures, remaining fixtures) derived from the existing saved team schedule.
- Existing calendar tiles and match detail panel are retained; no save schema changes.
- ZIP integrity checked. Android Gradle build/device validation still pending.


## Phase 70 update
- Squad player cards now provide clearer native drag feedback (lift, scale, opacity, haptic cue, settle animation).
- Existing tap-to-swap, long-press detail, and repository-backed slot persistence are retained.
- No save schema changes; music/cassette code untouched.
- ZIP integrity checked; Android Gradle build and on-device validation pending.

## Phase 130 — Native header parity pass
- Header crest moved to the left of the KeeyX identity and enlarged to match the 68px mobile reference in `baseline/legacy-hybrid/index.html`.
- Header actions now use a responsive grid: four columns in portrait and one compact row in landscape, avoiding a single over-wide action strip on narrow phones.
- Header background now follows the reference gradient, lower rounded corners, and theme-derived border; crest remains bound to the active save/club and opens the club screen when tapped.
- No save schema or gameplay logic changed. Android Gradle compilation and on-device visual regression remain required; this phase is not a claim of 100% UI parity.


## Phase 131 — Squad pitch proportion parity
- Native squad pitch portrait aspect updated to 68:100 (height/width 1.47), matching `.gpitch` in `baseline/legacy-hybrid/index.html`.
- Landscape pitch remains compact at 1.12 to preserve the side-by-side squad/bench layout.
- No player data, formation coordinates, save schema, or swap/captain interactions changed.
- Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 132 — Player reserve card parity
- Reworked the Squad reserve list into compact player cards with a portrait-style player tile, player name, position and availability status, overall rating, form grade, and fatigue.
- Kept the existing selection/tap behavior and all player, squad, and save data unchanged.
- Visual QA and Android Gradle compilation still require an Android SDK/device environment.


## Phase 133 — Player profile stat layout
- Player editor hero statistics now use a 2×2 layout (matches, goals, assists, red cards) so labels and values remain readable on narrow phone screens.
- Player identity, photo, rating, CA/PA, editor tabs, and save behavior are unchanged.
- Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 134 — Player editor tab navigation
- Replaced the horizontally scrolling six-tab player editor strip with a responsive 3×2 tab grid so Profil, Posisi, Kemampuan, Skill, Penampilan, and PESDB are all visible together on phone screens.
- Active-tab styling and the existing pane visibility/state behavior are retained; all editor fields remain mounted for the existing save flow.
- No player attributes, PESDB parsing, appearance metadata, or save schema changed. Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 135 — Player ability editor tiles
- Reworked individual player ability controls into theme-aware tiles with a clear attribute label/value header and a full-width slider underneath.
- Kept the same attribute indices, bounds, slider/text synchronization, and existing editor save/PESDB data flow.
- No player stats, calculations, or save schema changed. Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 136 — Player skill chip layout
- Replaced the single-column skill rows with a responsive two-column chip grid in the native player editor.
- Skill names wrap to two lines where needed; remove controls remain individually accessible and update the same in-memory skill list used by the existing save flow.
- Chip backgrounds and borders derive from the active theme colors. Skill IDs, mappings, and save schema are unchanged.
- Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 137 — Attacking/defensive play-style tiles
- Reworked the player editor's playing-style controls into two side-by-side theme-aware tiles for attacking and defensive roles, matching the two-column structure of the HTML reference.
- Added concise role hints while preserving the existing selectors, style IDs, repository update flow, and save schema.
- No gameplay calculations or player data were changed. Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 138 — player appearance editor parity
- Increased the player preview area slightly and added a concise swipe hint for front/back inspection.
- Appearance controls now restore the saved kit, boots, hair, and tattoo selections when the editor opens, and visibly highlight the active choice.
- Changing an option refreshes its selected tile and updates the preview consistently; metadata callback and save schema remain unchanged.
- No gameplay attributes or player identity data were modified. Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 156 — GLB registry integrity and asset readiness
- 34 packaged GLB assets reopened successfully; see `tools/pes_model/phase156_glb_registry_asset_audit.json`.
- Source model inventory: 127 FMDL, 17 FTEX, 7 SKL.
- Fixed registry behavior so absent player-specific GLBs are not assigned. Static component reference is separately labeled and not treated as a player model.
- Backend tests: 130/130 passed.
- Remaining blockers: verified SKL hierarchy/bind transforms, skinned GLB export, FTEX/material conversion, complete body assembly, native editor/viewer connection, and APK build.
