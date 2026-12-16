# Phase 78 — Disable legacy IML save import and migrate supplied career save

## Changes
- Production import flow now accepts encrypted `KXSV2` `.Xsave` files only.
- Unencrypted legacy `.imlsave` / `73ml-save` payloads are rejected with a migration message.
- Supplied `Test Klub-KeeyX (1).imlsave` was validated and migrated into a `keeyx-career-save` envelope, then encrypted using the same KXSV2 wire format as `SaveFileCodec` (AES-256-GCM, PBKDF2-HMAC-SHA256, 210,000 iterations, 16-byte salt, 12-byte nonce).
- The migrated save was decrypted and parsed again for round-trip verification. Its 11 tables and 33,698 rows were retained; summary remains FC Barcelona / 西甲 / season 9 / rank 3.

## Important
- The password is not stored in this report or project files.
- Keep the password securely. If it is lost, the encrypted save cannot be recovered.
- This is application-level rejection of legacy import, not secure erasure of old `.imlsave` copies from storage or backups.
- ZIP integrity and save round-trip were checked. Android compilation and device-level testing have not been run in this environment.
