# KeeyX Phase 14 — `.Xsave` round-trip audit

## Confirmed format
- The supplied `.Xsave` sample is a GZIP stream.
- Its outer JSON marker is `keeyx-career-save` (schema 1).
- Career data is stored under `career`; the nested `career.sourceSave` marker is `73ml-save`.
- Native repositories operate on the nested `sourceSave` object. Export must put the edited nested object back into the original career envelope so unrelated career metadata is retained.

## Code-path review
- `SaveFileCodec.read()` detects the `keeyx-career-save` envelope and exposes `career.sourceSave` to existing repositories.
- `SaveFileCodec.write()` returns the original JSON unchanged when no edits were marked; when dirty, it replaces only `career.sourceSave` and serializes the complete outer envelope.
- Legacy `73ml-save` input remains accepted for backward compatibility.
- Save Manager exports using the filename `KeeyX-save.Xsave`.

## Fixture checks performed
- GZIP header and decompression.
- Outer marker, schema, and nested marker.
- Required nested `summary` and `tables` structure.
- Table row widths match declared column counts.
- Simulated nested-save edit preserves outer career keys and updates only `career.sourceSave`.
- The original personal save fixture is not copied into this ZIP.

## Limits
- This is a format/round-trip audit using the supplied fixture and source-code review, not an Android device test.
- No APK build was performed in this phase.
- Keep a backup of the original `.Xsave` before testing imports/exports on the device.
