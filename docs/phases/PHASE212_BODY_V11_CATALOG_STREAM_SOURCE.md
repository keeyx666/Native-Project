# PHASE212 — BODY V11 CATALOG STREAM SOURCE

Date: 2026-12-19
Branch: main
Status: stream-based catalog input added; CI validation pending.

## Changes

- Added `BodyMaterialCatalog.fromInputStream(InputStream)`.
- The method reads UTF-8 JSON and delegates all schema, duplicate-ID, UV, and role checks to the existing catalog parser.
- The input stream remains caller-owned and is not closed by the loader. Android callers should open the asset with `AssetManager.open(...)` and close it using try-with-resources.
- Updated fixture loading tests to exercise the stream path.
- Added tests for malformed JSON and null stream input.

## Integration example

```java
try (InputStream input = context.getAssets().open("body-v11/material-catalog.json")) {
    BodyMaterialCatalog catalog = BodyMaterialCatalog.fromInputStream(input);
    // Pass validated metadata to a later asset/render pipeline.
}
```

The example is an integration pattern only. No production `body-v11/material-catalog.json` asset is added in this phase because the committed three-record fixture is explicitly representative, not the complete audited catalog.

## CI findings

Run 129 exposed Java compilation errors in JSON string escaping in an earlier test commit. The corrected test literals were committed in `5f4752aa3ae55b03d95cedd1e96fff70045482ea`. Subsequent stream-loader and test commits trigger new workflow runs; inspect their final status before treating validation as successful.

## Limits

- No binary FMDL/FTEX decoding.
- No texture file resolution or texture-role-to-sampler UV mapping.
- No PES shader implementation or Filament material creation.
- No APK build, Android device test, visual comparison, or performance claim.

## Next gate

Wait for the latest unit-test workflow to finish. If it passes, the next step is to define the complete, provenance-backed production catalog export from the source archive, not to promote the three-record test fixture into production.
