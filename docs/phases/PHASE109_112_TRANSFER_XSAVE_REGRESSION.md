# KeeyX Phase 109–112 — Transfer Commit, Finance Boundary, History & Xsave Regression

Date: 2026-12-14

## Phase 109 — Ownership and squad synchronization audit

- The existing native transfer commit is retained as the single transaction path for both purchases and player sales.
- It revalidates source ownership and player availability against a cloned copy of the latest save before committing.
- It updates world-player club/status/wage/contract end, buyer and seller club budget/payroll, transfer-window keyed counters, transfer history, and the matching gameplayer contract when that card row exists.
- It removes the moved card from every observed squad `player_list`; where the parallel `match_plan_settings.order` exists, it keeps indexes aligned and adjusts/resets captain index.
- Regression coverage already exists for stale ownership, missing clubs, multiple squads, absent order arrays, and repeat transfers.

## Phase 110 — Finance synchronization boundary

- Club budget and payroll fields in `iml_world_v1.clubs` are updated as part of the validated transfer transaction.
- The separate `iml_finance_v1` ledger and relationship records are deliberately left unchanged. The available fixture does not establish the complete accounting posting contract, ledger kinds, counterparty IDs, or relationship update semantics for a player sale.
- A new regression test asserts that the separate finance metadata remains byte-for-byte unchanged while verified world club budget/payroll and ownership fields update.
- This is an explicit compatibility boundary, not a claim that the separate finance ledger has been synchronized.

## Phase 111 — Transfer history verification

- `player_sale` remains a distinct history kind.
- Existing tests verify history retrieval and the committed sale record; the encrypted round-trip test now additionally checks `w2.buys` and `w2.sells` counters after reopening the save.
- Player names continue to use verified name aliases; when absent, stable card/world IDs are shown instead of fabricated names.

## Phase 112 — Encrypted .Xsave persistence regression

- The sale round-trip test exports the modified save through `SaveFileCodec.write()` with a test-only password and reopens it through the codec.
- Assertions cover new owner, both clubs' budget/payroll, wage and contract end in world and gameplayer data, sale history, transfer-window counters, squad membership, match order, and captain reset.
- The original source save is not used as a writable target by these tests.

## Verification status

- Source-level regression assertions were added/expanded.
- ZIP integrity and static source checks are performed during packaging.
- JUnit execution and Android/Gradle compilation have not been run in this environment because a Gradle executable/wrapper and Android SDK are not available. Device-level tests against the user's imported `.Xsave` remain required.
- Do not represent the separate finance ledger as synchronized until its actual transaction schema is verified.
