# Phase 46 — Manual Wallet Top-up

Status: source changes added to \`KeeyX-Update\`; deployment, migration execution, bank configuration, and bank end-to-end verification remain pending.

## User flow
1. Logged-in user opens Wallet and sees the server-configured bank destination.
2. User transfers the requested amount to that account.
3. User submits amount, sender name, and bank transaction reference.
4. Server creates a pending request; balance is unchanged.
5. Admin with \`approver\` or \`owner\` role and MFA verifies the actual bank record.
6. Approval atomically updates Wallet balance, inserts one ledger credit, marks the request \`paid\`, and writes an admin audit event. Rejection marks it \`failed\` and requires a reason.

## Configuration
Backend-only variables: \`TOPUP_BANK_NAME\`, \`TOPUP_BANK_ACCOUNT_NAME\`, and \`TOPUP_BANK_ACCOUNT_NUMBER\`.
Optional: \`TOPUP_TRANSFER_INSTRUCTIONS\`. API stays disabled until all three required destination
fields are configured. Bank details must never be embedded in the APK or source control.

## API
- \`GET /v1/wallet/topup-instructions\` — authenticated destination and limits.
- \`POST /v1/wallet/topups\` — authenticated \`{amount,payer_name,payment_reference}\`.
- \`GET /v1/wallet/topups/{id}/status\` — authenticated account-scoped status.
- \`GET /v1/admin/wallet/topups?status=pending|paid|failed\` — admin review queue.
- \`POST /v1/admin/wallet/topups/{id}/approve\` and \`.../{id}/reject\` — approver/MFA.

## Safeguards
- Amount: Rp10,000–Rp5,000,000; maximum three pending requests/account/rolling 24 hours.
- Bank transaction reference is unique case-insensitively.
- An admin cannot approve their own account's request.
- Row locking, pending-state checks, and unique \`wallet_ledger.topup_id\` prevent duplicate credits.
- Reviewer, timestamp, decision, and note are persisted; actions are audited.
- A reference is not proof. Admin must verify actual bank records.
- No proof-image upload is included in this phase.

## Boundaries
- New Wallet top-ups do not use Midtrans. Direct VIP checkout may still use Midtrans separately.
- Wallet is internal app credit; no cash withdrawal or user-to-user transfer exists.
- API deployment, migration, bank config, MFA enrollment, and actual bank-transfer tests remain external tasks.
