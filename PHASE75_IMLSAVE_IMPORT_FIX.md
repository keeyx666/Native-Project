# Phase 75 — Legacy .imlsave import and real .Xsave export

## Verified source sample
- Input: `KeeyX.imlsave`
- Container: GZIP (`1f 8b`)
- Decompressed payload: JSON, 4,173,618 bytes
- Root format: `73ml-save`
- Schema: 6
- Tables: 11
- All table rows match their declared column widths.
- `gameplayers`: 23 rows
- `iml_player_ratings`: 4,871 rows
- `iml_rating_rounds`: 435 rows
- `iml_match_telemetry`: 0 rows

## Changes
1. Legacy `73ml-save` imports are now always wrapped in the KeeyX `keeyx-career-save` envelope when exported, even if no edits were made. This prevents a legacy file merely being renamed `.Xsave`.
2. Existing `.Xsave` envelope metadata remains preserved for untouched imports.
3. Save picker no longer filters on a small MIME allow-list. Providers may label `.imlsave` as `application/x-gzip` or another MIME; the codec determines format from file bytes and content.
4. Regression tests assert untouched legacy import -> true `.Xsave` envelope export, plus gzip legacy import/export.

## Safety
- Original uploaded `.imlsave` is not modified.
- Android Gradle tests/build were not run because Gradle and Android SDK are unavailable in this environment.
