# Release Readiness — Phase 27

Status: **NOT RELEASE READY**.

Phase 27 adds provider-neutral account sign-in orchestration, an HTTPS identity-token exchange client, and session/VIP invalidation on logout. The app still has no real identity-provider SDK, production endpoint, backend account service, login UI, token refresh/revocation flow, or end-to-end authentication tests. VIP verification and payment features remain separate and are not made live by this phase.

Local JVM tests are authored but require the project's Gradle/JUnit environment to run. Full Android build, lint, APK signing verification, and physical-device tests remain outstanding.
