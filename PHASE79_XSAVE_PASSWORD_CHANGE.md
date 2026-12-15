# KeeyX Phase 79 — Change .Xsave Password

## Changes
- Added a **Ganti Password .Xsave** action to the native Save Manager.
- The action requires an active, already-open save. The existing import flow therefore requires the old password before this action can be used.
- The new password must contain at least 8 characters and is entered twice for confirmation.
- After confirmation, Android's document picker creates a new `.Xsave` file. The existing AES-256-GCM export path encrypts the save with the new password and fresh random salt/nonce.
- The original file is not overwritten. The user is instructed to verify the newly exported file before replacing/deleting the old copy.
- If the document picker is cancelled, the pending password buffer is cleared by the existing cancellation handler.

## User flow
1. Open the existing encrypted `.Xsave` with its current password.
2. Choose **Ganti Password .Xsave** in Save Manager.
3. Enter and confirm the new password (minimum 8 characters).
4. Save the newly generated `.Xsave` file.
5. Reopen the new file using the new password to verify it before retiring the old file.

## Security and limitations
- Password changes are a re-encryption/export operation; they do not alter the old file.
- The old password is still required to open the old file and load the save before changing its password.
- Losing the new password means the new file cannot be decrypted.
- The new password is not persisted by the app.

## Validation
- Source-level inspection completed and ZIP integrity checked.
- Android compilation and instrumented/device testing have not been run in this environment because Gradle/Android SDK are unavailable.
