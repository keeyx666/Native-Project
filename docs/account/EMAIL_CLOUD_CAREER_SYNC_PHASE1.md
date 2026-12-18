# Email Cloud Career Sync — Phase 1

## Scope
- Email OTP and Google remain account identity providers; email is not used as storage.
- Career snapshots are stored server-side per authenticated KeeyX account.
- .Xsave remains available for manual export/import and is not required for routine sync.
- API uses HTTPS bearer sessions and account identity resolved only from the server session.

## API
- GET /v1/me/career-sync returns revision, snapshot, checksum_sha256 and updated_at; 404 means no cloud snapshot yet.
- PUT /v1/me/career-sync accepts base_revision and snapshot. Initial upload uses revision 0. Updates require the exact current revision; stale clients receive 409 and the current revision/snapshot.
- Max snapshot payload: 64 MiB. Writes use a transaction, account-scoped advisory lock, and row lock.

## Android integration implemented on this branch
- NativeCareerCloudSyncApi performs HTTPS transport through NativeAuthenticatedRequestGuard on a background executor.
- MainActivity attempts upload from the existing autosave lifecycle and onStop; the current local save remains the durable local copy while offline.
- Initial cloud upload is allowed for a clean imported .Xsave as well as edited careers.
- A device without an active career or local autosave is offered an explicit cloud restore after sign-in.
- Restore sets the account's cloud revision only after the local save has loaded successfully.
- Existing local data is not automatically overwritten when the server already has a snapshot or when a stale revision is reported.
- Refresh-token network failures preserve the locally encrypted session. Server-rejected refresh credentials clear it. Refresh and logout operations are serialized across account runtime instances.

## Remaining release gates
- A user-facing local-vs-cloud conflict resolution flow is still required when both devices have career data; current behavior protects local data and reports the conflict instead of auto-overwriting.
- The periodic retry path relies on the app's local autosave and next autosave/onStop attempts; a dedicated persistent queue/status screen is not yet implemented.
- Apply migration 031 to the production database and deploy the backend with working email OTP, SMTP, HTTPS, and database configuration.
- Complete Android unit/build checks and two-device restore/concurrent-edit testing before release.
