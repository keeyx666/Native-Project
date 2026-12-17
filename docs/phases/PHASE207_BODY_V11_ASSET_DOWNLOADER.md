# KeeyX Body v11 Asset Downloader integration

## Scope
Adds a native downloader for the Body Global Model v11 source archive. The downloader stores the archive in the app-private no-backup directory and accepts it only after exact byte-count and SHA-256 validation.

## Files
- `app/src/main/assets/asset-packs/body-global-model-v11.json`: package manifest.
- `app/src/main/java/com/keey/x/KxBodyV11AssetDownloader.java`: native HTTPS downloader and integrity verifier.

## API
Call `KxBodyV11AssetDownloader.download(context, listener)` from a future Asset Downloader screen. Listener callbacks are delivered on the main thread. Use `isVerified(context)` to check whether the cached archive still matches the manifest. `getArchive(context)` returns its private-storage location.

## Safety / current limits
- Uses the exact GitHub Release URL, expected size (62,480,376 bytes), and SHA-256 from release metadata.
- Does not write to shared storage.
- Does not extract, patch, or replace live game assets.
- Does not claim that the source archive is a ready-to-render player model.
- Runtime assembly, skinning, deformation, and in-game validation remain separate work.
- This module is not yet wired to a visible screen; the existing legacy Data Pack popup remains disabled.
