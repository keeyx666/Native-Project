# Phase 187 release checklist

- [x] Canonical package ID `com.keey.x` retained.
- [x] Release workflow input values moved out of inline shell interpolation.
- [x] Version inputs validated before Gradle invocation.
- [x] Signing secrets remain external to the repository.
- [x] APK signature verification remains in the signed-update workflow.
- [x] Backend tests pass (102/102).
- [x] Static project audit passes (10/10).
- [x] Audio policy smoke test passes (17/17).
- [ ] GitHub Actions run on the owner's repository.
- [ ] Android JVM tests and APK build complete in CI.
- [ ] Signed APK installed and tested on a physical Android device.
