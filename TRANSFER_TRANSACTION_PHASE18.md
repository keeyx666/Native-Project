# KeeyX Phase 18 — Native Transfer Transaction

## Implemented in source

`NativeTransferRepository.commitTransfer(...)` now commits a transfer against a cloned save document and only writes the cloned structures back after validation succeeds.

The commit updates:
- world player ownership, wage, contract end season, status, and moved date;
- buyer club budget and payroll;
- seller club budget and payroll when the player is not a free agent;
- transfer-window `buys` / `sells` counters;
- `world.log` transfer history;
- the matching `gameplayers` card `_iml_contract` row when the card ID is present.

The transaction rejects insufficient buyer budget and wage-cap violations. It rechecks those values immediately before committing. A free-agent signing does not credit a seller club.

## Important data compatibility note

The implementation uses the observed `iml_world_v1` JSON structure (`players`, `clubs`, `w2`, `log`) and the observed `gameplayers` table shape (`id`, `serial`, `json`, `source`, `acquired_at`). If a card row is not present in the imported save, the world player and club data still update and the result reports `card_contract_updated=false`.

## Tests added

`NativeTransferRepositoryTest` covers a successful transfer and a rejected unaffordable transfer that must leave the original document unchanged. These tests are authored but have not been executed in this environment because Gradle/Android SDK are unavailable. Run `gradle :app:testDebugUnitTest` in a configured Android build environment.

## Scope not claimed

This phase does not yet implement contract negotiation, loan transfers, sell-to-AI offers, transfer-window opening/closing rules, server-authoritative multiplayer transfers, or financial accounting beyond the observed club budget/payroll fields and transfer history.
