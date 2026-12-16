# Phase 189 — Encrypted .Xsave Preflight

## Changes
- Updated `tools/scripts/test_xsave.py` to recognize the production `KXSV2` envelope used by `SaveFileCodec`.
- Added AES-256-GCM decryption using PBKDF2-HMAC-SHA256 (210,000 iterations), 16-byte salt, 12-byte nonce, and `KXSV2` authenticated additional data.
- The inspector reads the password only from `KEEYX_XSAVE_PASSWORD`; it is never accepted as a command-line argument and is never printed.
- Added bounded GZIP decompression and an encrypted-input size limit.
- Added deterministic tests for valid decryption, missing/wrong passwords, tampered ciphertext, and read-only behavior.
- Added the encrypted-save inspector test to both debug and signed-release CI workflows.

## Validation
- `python3 tools/scripts/test_xsave_encryption.py`: 4/4 checks passed.
- `python3 tools/scripts/final_audit.py`: 10/10 static checks passed.
- Backend `npm test`: 106/106 passed.
- Focused Android release-contract tests: 13/13 passed.
- The supplied `KeeyX-6Desember-Final.Xsave` was identified as a `KXSV2` encrypted file. Its content was not decrypted because no password was provided to this run. The inspector now reports this requirement cleanly rather than raising a UTF-8 decoding error.

## Limitations
- This phase does not alter or rewrite the user's save file.
- It does not prove Android import/export on a physical device; Android Gradle build and device regression remain required.
- The actual save was not decrypted or inspected in this phase because its password was not supplied to the process.
