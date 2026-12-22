# KeeyX password-free .Xsave Ed25519 signing

## What this protects

The server signs the canonical schema-2 career envelope with Ed25519. Android verifies the signature before opening an external .Xsave or a Cloud download. A byte/content edit after signing invalidates the signature, including an edit followed by recompression.

This is an integrity seal, not proof that offline gameplay was honest before signing. Competitive eligibility must continue to use server-authoritative roster and match validation. The signing endpoint validates the save container and structure; it does not certify competitive eligibility.

## Create the key pair

Generate a dedicated key pair on a trusted machine. Keep the private PEM outside the repository and restrict its filesystem permissions.

```bash
node --input-type=module -e "import {generateKeyPairSync} from 'node:crypto'; import {writeFileSync} from 'node:fs'; const {privateKey,publicKey}=generateKeyPairSync('ed25519'); writeFileSync('xsave-ed25519-private.pem',privateKey.export({type:'pkcs8',format:'pem'}),{mode:0o600}); const der=publicKey.export({type:'spki',format:'der'}); writeFileSync('xsave-ed25519-public-base64.txt',der.subarray(der.length-32).toString('base64')+'\\n');"
```

Never commit the private PEM, its contents, or any private-key secret to GitHub.

## Backend deployment

Set these variables in the backend secret/environment configuration:

- XSAVE_ED25519_PRIVATE_KEY_PATH: absolute path to the private PEM mounted securely on the backend host.
- XSAVE_ED25519_KEY_ID: keeyx-ed25519-v1 for the first key.

The backend derives the matching public key from the configured private key and requires valid signatures for Cloud uploads. Without the private key configured, signing returns 503 xsave_signing_not_configured and Cloud uploads fail closed.

## Android release build

Read the raw 32-byte public key from xsave-ed25519-public-base64.txt and configure:

- KEEYX_XSAVE_PUBLIC_KEY_BASE64: Base64 raw Ed25519 public key.
- KEEYX_XSAVE_KEY_ID: same key ID as the backend.

The public key is safe to embed in the APK. The private key is never part of Android build configuration.

## Existing unsigned files

Schema-1 .Xsave files created before this rollout do not contain a signature. The app cannot determine retroactively whether they were modified before signing existed. They are not accepted by the strict external-import or Cloud paths; local autosave recovery retains a separate compatibility reader. A migration process must explicitly treat old files as unverified before they can become signed schema-2 files.

## Key rotation

Introduce a new key ID and pin both old and new public keys in an app release before switching the backend signer. Keep the previous public key available while old signed files remain in use. Do not reuse a key ID for different key material.

## Signing endpoint abuse controls

The authenticated `POST /v1/xsave/sign` endpoint is limited to 5 signing requests per account per minute and 100 per account per UTC day. Quotas are stored in PostgreSQL so a process restart does not reset them. A quota response uses HTTP 429 with `xsave_signing_rate_limited`.

This is resource-abuse protection only. A server signature proves that the signed bytes have not changed since signing; it does not prove that an offline career snapshot was honest before the server received it. Competitive eligibility must continue to rely on server-authoritative match and roster state.
