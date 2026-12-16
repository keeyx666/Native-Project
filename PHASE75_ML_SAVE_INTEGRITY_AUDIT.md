# Phase 75 — Master League Save Integrity Audit

Basis: Phase 74 ZIP. This phase keeps the existing `.Xsave` envelope, encryption, legacy `73ml-save` import path, and save schema unchanged.

## Verified source behavior
- `.Xsave` import requires `career.sourceSave`; malformed envelopes are rejected.
- Password-protected export is mandatory through `SaveFileCodec.write(document, output, password)`; the no-password writer rejects the operation.
- Export is blocked when the source schema is newer than `SaveGuard.KNOWN_SCHEMA_MAX` (currently 6).
- Unknown/changed required table structure is guarded by `SaveGuard.problem()` for read-only behavior.
- Existing `.Xsave` envelope metadata is retained when the document is edited; untouched envelopes preserve their original JSON.
- Legacy `73ml-save` imports remain supported and are wrapped in the KeeyX career envelope on export.
- Save edits are marked through `SaveIntegrity`; competitive eligibility is fail-closed and server validation remains authoritative.

## Phase 75 test additions
- Confirm known schema 6 may pass the export-version gate while schema 7 is blocked.
- Confirm missing schema is not falsely described as a newer schema, while the structural guard still rejects it for editing.

## Important limitation
This is a source-level audit and test addition, not proof of a successful Android build or device restore drill. Gradle tests and real `.Xsave` import/export on-device must still be run. Do not raise `KNOWN_SCHEMA_MAX` without inspecting a real newer save fixture.
