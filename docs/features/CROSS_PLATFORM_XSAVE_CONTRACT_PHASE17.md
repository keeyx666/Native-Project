# KeeyX Cross-Platform Save Contract — Phase 17

Status: specification derived from the current Android `SaveFileCodec`; this document does not claim that an iOS client or cloud sync has been implemented.

## 1. Current file contract

- Extension: `.Xsave` for current KeeyX career files.
- Container: UTF-8 JSON compressed with GZIP when written by the Android codec.
- GZIP signature: bytes `1F 8B`. Portable `.Xsave` files must be GZIP; uncompressed JSON is rejected by external import.
- Current outer format identifier: `keeyx-career-save`.
- Current outer schema: integer `1`.
- Required career payload: `career.sourceSave`.
- Nested legacy payload format: `73ml-save`; its schema is retained as stored (the supplied legacy file was schema 6).
- Nested payload requires `tables`; every table requires `cols` and `rows`; each row must have exactly the same number of cells as `cols`.
- Android reader rejects uncompressed payloads larger than 64 MiB.

## 2. Compatibility requirements for a future iOS client

1. Detect GZIP by signature, not by filename alone.
2. Decode JSON as UTF-8.
3. Recognize `format=keeyx-career-save` and require `career.sourceSave`.
4. Preserve unknown outer-envelope fields and unknown nested save fields when editing.
5. Preserve the nested `73ml-save` schema and table data unless a separately versioned migration explicitly changes them.
6. Validate table shape (`cols`, `rows`, equal row width) before accepting a save.
7. Enforce a decompressed-size ceiling no greater than Android's current 64 MiB limit.
8. When no edits were made, avoid needlessly rewriting the JSON payload.
9. When edits are made, replace only `career.sourceSave` and preserve other envelope metadata.
10. Treat malformed, truncated, or unsupported saves as import errors; never silently reset or overwrite the user's career.

## 3. Migration and sync safety

- Portable `.Xsave` imports require the password-free GZIP `keeyx-career-save` envelope and a valid `career.sourceSave`.
- Bare `.imlsave` / `73ml-save` payloads are rejected by external import, even if the filename is changed to `.Xsave`.
- KeeyX internal autosave, private backup and slot restore retain a separate trusted compatibility reader to preserve existing progress; this reader is not used by the file picker or cloud restore.
- Cloud sync is not implemented by this codec. A future sync service needs server-side revision IDs, conflict detection, explicit user choice for conflicts, and immutable backups before replacement.
- Do not use timestamps alone to decide which career save wins.
- Do not assume that Android's `org.json` serialization is byte-identical to Swift's JSON encoder. Compatibility is semantic JSON preservation, not byte-for-byte output after edits.

## 4. Current implementation boundaries

The Android codec handles password-free portable `.Xsave` export, strict external import, and structural validation. It does not implement cross-device sync, account identity, password-based portable encryption, encryption-at-rest policy, cloud backup, merge logic, iOS decoding, or server validation. Transfer, finance, and contract repositories in the current source still expose read/preview operations in important paths; a valid save container does not mean every gameplay transaction is implemented.

## 5. Test coverage added in Phase 17

The JVM test suite now includes checks for: dirty legacy upgrade, preservation of existing envelope metadata, rejection of missing `career.sourceSave`, untouched legacy JSON payload preservation, and rejection of malformed table row widths. These tests are source additions only and have not been executed in this environment because the project has no Gradle wrapper and the Android/Gradle toolchain is unavailable here.
