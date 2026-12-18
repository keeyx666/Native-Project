# Email Cloud Career Sync — Phase 1

## Scope
- Email OTP remains the account identity provider.
- Career snapshots are stored server-side per authenticated account; email is not used as storage.
- .Xsave remains available for manual export/import and is not required for routine sync.
- API uses HTTPS bearer sessions and account identity resolved only from the server session.

## API
- GET /v1/me/career-sync returns revision, snapshot, checksum_sha256 and updated_at; 404 means no cloud snapshot yet.
- PUT /v1/me/career-sync accepts base_revision and snapshot. Initial upload uses revision 0. Updates require exact current revision; stale clients receive 409 and the current revision/snapshot.
- Max snapshot payload: 64 MiB. Writes use a transaction and row lock.

## Android
NativeCareerCloudSyncApi is the HTTPS transport. It requires NativeAuthenticatedRequestGuard, which refreshes the KeeyX session before each request. Invoke it only from a background executor.

## Remaining integration gates
This phase provides the server contract and Android transport only. The app's career-save owner must call upload after a successful local save and download before opening a career on a new device. Do not automatically overwrite a dirty local career: resolve a 409 by reconciling the newer revision. Deployment requires applying migration 031 and configuring the existing email OTP backend. Build/device verification must pass before release.
