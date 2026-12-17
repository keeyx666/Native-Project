# Phase 129 — Firebase Cloud Messaging server dispatch

## Delivered
- Firebase Cloud Messaging HTTP v1 dispatcher using the existing `google-auth-library` dependency and Application Default Credentials.
- Dispatch is best-effort and never rolls back a successful match/transfer/contract transaction.
- Push events are emitted after commit for verified online-league match results, incoming transfer offers, accepted/rejected offers, and contract sign/renewal confirmation.
- Invalid/unregistered FCM device tokens are deactivated automatically.
- Payload includes a small category and navigation identifiers; no email, access token, or private account data is sent.

## Required server configuration
- `FIREBASE_PROJECT_ID`: Firebase project ID.
- `GOOGLE_APPLICATION_CREDENTIALS`: path to a service-account JSON file mounted securely in the server runtime. The service account needs permission to send Firebase Cloud Messaging messages for this project.
- Keep the service-account file outside the repository and ZIP. Never put it in Android assets, GitHub source, or the APK.

The dispatcher remains disabled safely when either variable is absent. Device tokens must already be registered through `/v1/notifications/push/register`.

## Not included / deployment requirements
- No Firebase credentials are bundled and no live FCM delivery was attempted.
- This phase does not add the Android Firebase Messaging SDK/service or generate FCM tokens on-device; those need Firebase Android app configuration and a separate native client integration phase.
- Schedule-created and contract-expiry background jobs are not wired to push in this phase.
- Deploy migration `030_push_device_tokens.sql` before enabling registration/dispatch if it has not already been applied.
