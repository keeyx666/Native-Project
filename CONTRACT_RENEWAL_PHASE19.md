# KeeyX Native — Phase 19: Contract Renewal Commit

## Implemented in source
- Added `NativeContractRepository.commitRenewal(cardId, proposedWeeklyWage, proposedYears)`.
- Validates player/card mapping, club existence, wage values and 1–5 year term through the preview path.
- Calculates payroll as current payroll minus the player's previous world wage plus the proposed wage; enforces a positive wage cap when configured.
- Updates both `world.players[*].wage/until` and the matching `gameplayers` card `_iml_contract` record.
- Appends a renewal record under `iml_finance_v1.renewal_talks[cardId]`.
- Uses cloned JSON structures and writes back only after all validations and updates succeed.
- Marks the save dirty so export writes the updated career data.

## Tests added
`NativeContractRepositoryTest` covers a successful renewal and a wage-cap rejection that must leave the save unchanged.

## Verification limitation
Tests have been authored but not executed in this environment because Gradle/Android SDK are unavailable. Run `gradle :app:testDebugUnitTest` in a configured Android build environment. These tests do not constitute a successful APK build or device QA.

## Data assumptions to validate against production saves
- `gameplayers` card rows use card ID at column 0 and JSON payload at column 2.
- World-player records expose `card`, `wage`, `until`, and `club`.
- Club records expose `payroll` and optional `wage_cap`.
- Renewal history is stored under `iml_finance_v1.renewal_talks`.
