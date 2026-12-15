# KeeyX Android release signing

The signed-update workflow requires these GitHub Actions repository secrets:

- `KEYSTORE_BASE64`: Base64-encoded persistent Android release keystore (`.jks`).
- `KEYSTORE_PASSWORD`: keystore password.
- `KEY_ALIAS`: alias of the release key.
- `KEY_PASSWORD`: password for that key.

Keep the keystore and passwords outside the repository. Do not commit them, place them in the ZIP, or share them in chat. Use the same keystore and key alias for every future update of package `com.keey.x`; otherwise Android will reject the update as a signing mismatch. If the signing key is lost, an installed app generally cannot receive a normal in-place update signed by a different key.

The `Build KeeyX Native APK` workflow creates a debug APK for installation/testing. It is not a production-signed release. The `Build KeeyX Native Signed Update` workflow creates a signed release APK and verifies its signature before upload. Both workflows run backend tests and Android JVM tests before packaging.
