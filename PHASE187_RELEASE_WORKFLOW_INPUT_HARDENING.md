# Phase 187 — Release workflow input hardening

## Changes
- Moved manually supplied Android version name/code from inline shell interpolation into step environment variables.
- Validated version name and version code using quoted environment values before using them in Gradle commands.
- Reused environment variables for Gradle version properties and artifact metadata.
- Kept signing credentials sourced only from GitHub Secrets and the temporary runner keystore path.
- Preserved APK signature verification with `apksigner` and the canonical Android ID `com.keey.x`.

## Verification performed
- Backend Node test suite: 102/102 passed.
- Static project audit: 10/10 passed.
- Audio policy smoke test: 17/17 assertions passed.
- Release workflow hardening checks: 5/5 passed (input indirection, quoted validation, no direct shell interpolation, secret-only signing inputs, APK signature verification).

## Not verified
- GitHub Actions was not executed against the owner's repository.
- Android Gradle compilation and JVM unit tests were not run locally because this environment has no Gradle executable/wrapper or Android SDK.
- No APK was built or installed on a device in this phase.
- A signed release still requires the owner's persistent keystore and four GitHub Secrets.
- Backend deployment, database migrations against production, live payment integration, and populated official football catalog remain outside this verification.
