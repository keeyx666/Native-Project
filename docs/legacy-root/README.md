# KeeyX Native

Android Java migration project for KeeyX.

- Application ID: `com.x.keeyx2`
- App label: `KeeyX`
- Minimum Android: 8.0 (API 26)
- Java: 17
- Build workflow: `.github/workflows/build-native.yml`

The project currently contains a native Android foundation and partial feature ports. It is not yet a complete feature-equivalent replacement of the original app. See `NATIVE_MIGRATION_STATUS.md` for implemented modules, remaining work and release gates.

## Build
GitHub → Actions → **Build KeeyX Native APK** → Run workflow. Download the `KeeyX-Native-<version>` artifact after a successful run.
