# KeeyX Phase 106–108 — Player Name Resolution & Sale Validation

Date: 2026-12-14

## Changes

- Native player rows now resolve known name fields in priority order: `name`, `player_name`, `name_en`, `name_ja`.
- When no name field exists, the UI uses a stable card-ID label (`Nama belum tersedia • Card ...`) rather than repeating the misleading generic `Pemain tanpa nama` label.
- Transfer-market summaries and transaction history use the same known name-field fallback. When the world record has no name, the summary identifies the player using its card ID or world-player ID; it does not invent a real-world name.
- The sell dialog now pre-fills the sale fee from the saved world-player market value when that value is positive. The value remains editable.
- The fee field accepts decimal values. Empty, non-finite, zero, or negative fees are rejected with a clear validation message before a transaction is attempted.
- The repository continues to enforce `transferFee > 0`; no unsafe relaxation of transaction validation was made.

## Source-data limitation

The inspected 6 December `.efsave` contains 1,750 gameplayer rows. A direct read found 1,563 rows without any populated `name`, `player_name`, `name_en`, or `name_ja` field. The save's `managed_cards.payload` rows also did not contain a name field for those records. Therefore the app can display the card identity safely, but cannot restore missing real player names without a verified player-name catalogue or a second authoritative save/database. No names are guessed.

## Tests added

- Name alias resolution and stable card-ID fallback in `NativeTransferRepositoryTest`.
- Zero-price sale rejection without save mutation.

## Verification status

- ZIP input integrity had already been checked by the archive reader.
- Source edits and test additions are present.
- Gradle/JUnit and Android build were not run in this environment because Gradle/Gradle Wrapper and Android SDK are unavailable. Device-level sale and `.Xsave` regression tests remain required.
