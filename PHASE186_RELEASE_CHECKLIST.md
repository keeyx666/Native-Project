# KeeyX Release Checklist — Phase 186

- [x] Android namespace and application ID set to `com.keey.x`.
- [x] Java package paths use `com/keey/x`.
- [x] CI workflows explicitly install Android 35 platform and build-tools 35.0.0.
- [x] Backend automated tests pass in current environment (102/102).
- [x] Release signing key is external to the repository.
- [ ] Run debug build in GitHub Actions and inspect `KeeyX.apk`.
- [ ] Configure persistent release keystore secrets and run signed update workflow.
- [ ] Install and test on physical Android devices.
- [ ] Deploy and security-review backend; configure production provider credentials.
- [ ] Populate trusted official player identity catalog from licensed data.
- [ ] Validate complete feature parity and `.Xsave` import/export on-device.
