# PHASE207 - Body v11 native asset downloader

## Implemented in this phase
- Native Settings > Aset screen for Body Global Model v11.
- HTTPS download to KeeyX app-private no-backup storage.
- Exact archive byte-count and SHA-256 validation before accepting the archive.
- Partial downloads are discarded; an invalid archive is never marked verified.
- Redirects are restricted to HTTPS GitHub release hosts: github.com, release-assets.githubusercontent.com, and objects.githubusercontent.com.
- Native unit-test and debug APK compilation are included in PR validation.

## Verified archive contract
- Filename: New.Body.Global.Model.v11.zip
- Expected size: 62,480,376 bytes
- SHA-256: 177d7350c27326b4b0f42c0d35ed165babb029cc16d6824985c3ed63fb6ca84a
- Release tag: leeyx-body-v11

## Strict limits
A successful download means only that the source archive matches the published size and digest. This phase does not extract, patch, or activate the model. Runtime assembly, skeleton mapping, skinning/deformation, and in-game player validation remain separate phases and must pass their own tests before the asset can be used in matches.

## Storage
The archive is stored under the app's private no-backup directory. It is not written to shared storage and is not exposed to other apps.
