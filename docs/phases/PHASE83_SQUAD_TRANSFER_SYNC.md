# Phase 83 — Transfer Market, Free Agent, Sale & Squad Synchronization

## Implemented in this source update
- Transfer-market search and free-agent signing remain available.
- Owned-player sale flow validates seller ownership and routes through the atomic transfer commit.
- Transfer commit updates player ownership, contract, buyer/seller budget and payroll, transfer-window counters, transfer history, and matching gameplayer contract data.
- Transfer commit removes the moved gameplayer card from `squads.rows[*][1].squad_data.player_list`.
- When the parallel `match_plan_settings.order` array exists, the matching entry is removed and captain index is cleared/decremented as appropriate. If `order` is absent, the player is still removed from `player_list` and captain state is reset when that structure exists.
- Squad rows with a missing `order` array can still have the player removed; unknown/malformed rows are left untouched.

## Verification status
- Repository tests cover sale ownership validation, budget/payroll changes, sale history, squad removal, order alignment, and captain reset.
- ZIP integrity is checked during packaging.
- Android Gradle build and JUnit execution remain pending because this environment has no Gradle executable/wrapper or Android SDK.
- Sale commit now revalidates the expected seller club against the cloned save immediately before mutation, preventing a stale ownership snapshot from crediting the wrong seller.
- Added a regression test for removing a sold player and resetting captain when the squad has no `order` array.
- Sale commit now revalidates the expected seller club against the cloned save immediately before mutation, preventing a stale ownership snapshot from crediting the wrong seller. A regression test covers this stale-ownership case.
