# KeeyX Native — Phase 20: Free-Agent Signing

## Implemented
- Added `NativeTransferRepository.signFreeAgent(worldPlayerId, buyingClubId, weeklyWage, contractYears)`.
- Requires `club == 0` and `status == "free"`; players still attached to a club cannot enter this path.
- Applies a zero transfer fee through the existing atomic transfer commit path.
- Updates player ownership/status, contract wage and end season, buyer payroll, transfer-window buy counter, transfer history, and matching card contract when present.
- Leaves the buyer club transfer budget unchanged because the transfer fee is zero.
- Normal transfers remain available through `commitTransfer`.

## Tests added
- Successful free-agent signing checks zero fee, ownership, active status, payroll, budget preservation and transfer history.
- Non-free-agent signing is rejected and the serialized save is asserted unchanged.

## Verification limitation
JUnit tests were authored but not executed here because this environment has no Gradle wrapper, Gradle installation, or Android SDK. Run `gradle :app:testDebugUnitTest` in a configured Android environment. No APK build or device QA is claimed.
