# Phase 122 — Online Transfer Negotiation & Club Budgets

- Added migration `028_online_transfer_finances.sql`.
- Each online club receives a season-scoped starting budget of 100,000,000 KX; existing memberships are backfilled idempotently.
- Transfer offers carry a negotiated fee from 0 to 1,000,000,000 KX. Zero means a free transfer.
- Recipient sees the fee and can accept/reject. On acceptance, server locks both club budgets in stable account order, checks available funds and balance ceiling, updates both rosters, settles the fee, records the transfer, and resolves the offer in one DB transaction.
- Added authenticated `GET /v1/online/leagues/transfers/budget?season_id=...` endpoint.
- Native transfer UI displays the club's online budget and lets the user enter the offered fee. Incoming offer rows display the requested fee.
- All finance is isolated to online league season budgets; offline Master League finances/save are untouched.

Validation: `node --check src/server.js` passed; online league management and roster tests passed 11/11. Database migration/live transaction tests and Android Gradle/device tests were not run.
