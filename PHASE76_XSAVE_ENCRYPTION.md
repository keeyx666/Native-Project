# Phase 76 — Portable encrypted .Xsave

## Security model
- New `.Xsave` exports are compressed, then encrypted using AES-256-GCM.
- Key derivation: PBKDF2-HMAC-SHA256, 210,000 iterations, random 16-byte salt.
- Each export uses a fresh random 12-byte nonce.
- GCM authentication detects changed ciphertext; incorrect passwords and tampering are rejected.
- The password is entered by the user on export and is required again on any device that imports the file.
- No device-only key or IMEI is used, so a save can move between phones.
- The app does not retain the password as a persistent setting. It clears the in-memory char array after export/import handling.

## App behavior
- Export prompts for a password (minimum 8 characters).
- Import detects encrypted `.Xsave` by its KXSV2 header and prompts for that password.
- Old `.imlsave` and unencrypted legacy saves remain importable for migration; all new exports use encrypted `.Xsave`.
- Existing internal save editing continues in KeeyX; exported files are encrypted at rest.

## Limits
- This provides confidentiality and tamper detection when the password remains secret. It cannot stop a person who knows the password and reverse-engineers the format from deliberately rebuilding a modified file.
- Lost passwords cannot be recovered by KeeyX. Users should keep a secure copy of the password.
- Android Gradle build and instrumentation tests were not run: Gradle and Android SDK are unavailable in this environment.
