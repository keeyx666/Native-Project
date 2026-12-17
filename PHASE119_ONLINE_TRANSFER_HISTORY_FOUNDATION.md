# Phase 119 — Online Transfer History Foundation

- Added migration `026_online_player_transfers.sql` for server-owned, auditable player transfer events scoped to a league season and division.
- Added authenticated, member-scoped `GET /v1/online/leagues/transfers?season_id=<uuid>` with optional `player_key` filter and a 100-row cap.
- Responses intentionally omit account IDs and other private account data.
- Added native API client methods for season transfer history and player-specific transfer history.
- This phase establishes the ledger and read API only. It does not yet execute transfers or mutate roster snapshots; that requires the next phase's transaction-safe transfer workflow and eligibility rules.
