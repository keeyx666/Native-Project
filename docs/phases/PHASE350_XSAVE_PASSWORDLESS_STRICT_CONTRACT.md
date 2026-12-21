# PHASE350 — Passwordless Strict .Xsave Contract

Status: implementation committed to the isolated branch `fix/xsave-passwordless-strict-import`; CI/device validation pending.

## Final product decision

Portable KeeyX `.Xsave` files do not use a password. The supported portable container is GZIP-compressed UTF-8 JSON with the KeeyX envelope:

- `format = keeyx-career-save`
- `schema = 1`
- `career.sourceSave` containing the validated `73ml-save` payload
- nested `tables` with valid `cols` and `rows` widths

## Import boundary

- User-selected local files must use the strict `SaveFileCodec.readXsave` reader.
- Cloud downloads must use the same strict reader.
- Raw JSON, uncompressed payloads, legacy GZIP `73ml-save`, unknown envelopes, malformed tables, and old password-protected `KXSV2` files are rejected by external import.
- Renaming a legacy `.imlsave` file to `.Xsave` does not convert its contents and must not make it importable.
- File extension/MIME labels are not treated as proof of file format.

## Internal compatibility

KeeyX-managed autosave, private backups, and five local career slots retain the existing internal compatibility reader so that existing user progress is not discarded during this change. These internal paths are not used by the external file picker or cloud restore.

## Cloud and server

Cloud validation now requires the same password-free GZIP envelope and no longer accepts a bare legacy `73ml-save` payload. The server-side structural inspector validates the same envelope and explicitly reports that password protection is not used.

## Integrity and recovery

- Enforce compressed and decompressed size limits.
- Validate envelope version, nested source format/schema, table columns, row arrays, and row widths.
- Reject invalid files before replacing the active career.
- Keep the current active save unchanged on import/restore failure.
- Preserve autosave, backups, slots, and cloud revision conflict checks.

## Changed implementation

- `SaveFileCodec.readXsave`: strict external passwordless reader.
- `MainActivity.importSave`: strict local import.
- `GameScreens.restoreCloudSave`: strict cloud restore.
- `backend/src/cloud-career-saves.mjs`: mandatory envelope.
- `backend/src/xsave-server-parser.mjs`: passwordless structural inspector.
- Java/backend/Python regression tests and native CI workflow updated.

## Validation status

Source changes are committed on the feature branch. This document does not claim that CI, Android build, or device tests have passed. Those checks must complete before merge to `main`.

## Supersedes

This phase supersedes the password/encryption requirements described in PHASE76, PHASE78, PHASE79, and PHASE189 for the portable `.Xsave` format. Those documents remain historical records; their password-based portable format is no longer the product contract.
