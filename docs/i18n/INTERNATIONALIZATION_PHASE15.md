# Phase 15 — Legacy Save Upgrade to .Xsave

## Change
- A legacy `73ml-save` document remains unchanged when imported and exported without edits.
- Once a legacy document is marked dirty and exported, `SaveFileCodec` now wraps it in the current `keeyx-career-save` envelope (`schema: 1`, `career.sourceSave`).
- Existing `.Xsave` envelopes continue to retain their outer career metadata; only `career.sourceSave` is replaced after edits.
- The original `.imlsave` input is never modified by the codec; export writes to the caller-provided output stream.

## Validation performed
- Ran `tools/scripts/test_xsave.py` against the supplied `KeeyX.imlsave` fixture.
- Confirmed legacy marker, schema, 11 tables, and 5,599 rows.
- Simulated migration into the `.Xsave` envelope and JSON reopen; nested source data remained equal.
- The script is a Python structural/migration simulation, not execution of Android Java code.

## Still required
- Run Java/Android unit or instrumentation tests with the Android toolchain.
- Perform a real app import → edit → export → re-import test on a copy of the save.
- Verify the app's file picker/export extension and ensure `.Xsave` is used for migrated output.
