# KeeyX Release v11 integration

- Release `leeyx-body-v11`: 22 assets, 7,742,920,860 bytes total.
- Manifest records exact byte sizes, SHA-256 digests, GitHub asset IDs, and release download URLs.
- `ReleaseAssetManager` downloads a selected asset to private app storage, resumes with HTTP Range where supported, verifies exact size and SHA-256, then promotes the verified temporary file.
- Existing `DataPackManager` (DATA/KOMENTATOR) is intentionally untouched.
- Assets are not extracted or activated automatically; archive contents and game compatibility must be inventoried before wiring them into gameplay.
- The APK does not bundle the 7.74 GB release. Downloads must be user-selected and storage-aware.
- This does not certify complete skinned player models or FMDL/CPK runtime compatibility.
