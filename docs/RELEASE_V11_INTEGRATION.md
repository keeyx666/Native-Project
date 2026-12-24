# KeeyX Release v11 integration

## Live Release synchronization — 24 December 2026

The live GitHub Release `leeyx-body-v11` was re-read from its asset API before this branch update:

- Live Release inventory: **35 assets**, **20,058,098,481 bytes** total.
- Curated on-demand application catalog: **19 currently live assets**, **7,251,086,568 bytes** total.
- The catalog is built only from live Release asset metadata: exact byte size, SHA-256, GitHub asset ID, and download URL.
- Three stale catalog records were removed because their Release assets no longer exist: `dt41_bra_all.cpk`, `dt43_bra_x36.cpk`, and `New.Body.Global.Model.v11.zip`.
- The other **16 live assets** remain recorded in `app/src/main/assets/release-v11-manifest.json` with explicit exclusion policies. Save backups are not offered as app-distribution assets; `0.zip` remains reference-only; the APK is container-inspection-only; and the research archives are not treated as production inputs.
- `ReleaseAssetManager` downloads one selected curated asset into app-private storage, supports HTTP Range resume, verifies exact size and SHA-256, then promotes the verified temporary file.
- The APK does not bundle these multi-gigabyte source files. The branch stores their verified catalog and integration logic; binary payloads remain on the GitHub Release and are fetched on demand. This avoids creating duplicate copies of very large files in Git history.
- Existing `DataPackManager` (DATA/KOMENTATOR) is intentionally untouched.
- Assets are not extracted or activated automatically; archive contents and game compatibility must be inventoried before wiring them into gameplay.
- This does not certify complete skinned player models or FMDL/CPK runtime compatibility.

## Body Global Model v11 source status

The live Release no longer contains `New.Body.Global.Model.v11.zip` (the prior asset ID `893780623` returns not found, and the name is absent from every current repository release). The Body v11 screen must therefore not offer a download that cannot succeed. The existing extracted/reference assets are left untouched; `0.zip` is not substituted because it is reference-only. A new verified source archive is required before the download control can be re-enabled.
