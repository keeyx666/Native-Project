# KeeyX Manual Wallet Top-up — Phase 46 Design

## Decision
- Top-up gateway: manual transfer with administrator reconciliation.
- VIP payment modes: both direct payment and KXP Wallet balance.
- Top-up bonus: enabled, but rates and campaign dates must be configured server-side before public release.
- Currency: IDR. Wallet balance is internal KeeyX credit (KXP display), not cash, not withdrawable, and not transferable.

## Existing baseline (main)
- Phase 41 backend currently creates Midtrans Snap top-ups and credits only after verified provider settlement.
- Phase 42 native Wallet client/UI supports the Midtrans checkout flow.
- Phase 43/44 support wallet-funded VIP purchases and native plan selection.
- Do not remove these working paths while adding manual mode. Keep Midtrans code available behind a server-selected provider setting until manual mode is fully tested.

## User flow
1. User selects a fixed top-up amount (Rp10.000–Rp5.000.000) from the server catalog.
2. Server creates a pending manual top-up request and returns only the configured transfer instructions (bank/e-wallet destination, account name, amount, unique payment reference, expiry).
3. User makes the transfer outside the app and submits sender name plus bank transfer reference. Do not accept a client-supplied paid flag, balance, bonus amount, or VIP entitlement.
4. Request becomes `pending_review`. App displays request ID, amount, reference, expiry, and status. It must clearly say KXP is not credited yet.
5. An authorized KeeyX finance operator compares the transaction against the actual receiving account statement. Only then may the operator approve or reject the request.
6. Approval is a single database transaction: lock request and wallet, verify pending state, calculate bonus from the active server-owned campaign, credit base amount + bonus exactly once, append immutable ledger entries, mark request paid, and write an admin audit event.
7. Rejection records a reason and does not change wallet balance. User can create a new request; no request can be approved twice.

## Status model
- `pending_transfer`: request created; transfer details shown.
- `pending_review`: user submitted sender/reference details; awaiting reconciliation.
- `paid`: approved and credited.
- `rejected`: operator rejected; no credit.
- `expired`: request expired; no credit.

## Proposed API contract
- `GET /v1/wallet/topup-catalog`: allowed amounts, currency, current bonus campaign summary, and configured payment instructions.
- `POST /v1/wallet/manual-topups`: authenticated; body contains only amount. Returns request ID, payment reference, expiry, and instructions.
- `POST /v1/wallet/manual-topups/{id}/submit`: authenticated owner; sender name and transfer reference only; rate-limited and length-validated.
- `GET /v1/wallet/manual-topups/{id}`: authenticated owner status.
- `GET /v1/admin/wallet/manual-topups?status=pending_review`: finance operator queue.
- `POST /v1/admin/wallet/manual-topups/{id}/approve`: finance approver; server-side transaction, ledger, campaign bonus, and audit.
- `POST /v1/admin/wallet/manual-topups/{id}/reject`: finance approver; requires a reason and audit record.

## Bonus policy
- Bonus rates are not hard-coded in the Android app and are not accepted from clients.
- Store campaign thresholds, percentages, start/end times, and enabled state on the server.
- Show the exact bonus and total KXP before the user confirms a top-up request.
- Do not advertise a bonus if no active campaign is configured.
- Admin changes to a campaign must be audited. Use integer arithmetic and explicit rounding rules.

## Security and operational controls
- Admin approval requires an active finance-capable staff role and MFA according to the existing admin policy.
- Use row locks and a unique ledger reference to prevent duplicate credits.
- Enforce account ownership on all user endpoints; never expose another account's request.
- Validate amount, sender/reference lengths, request expiry, rate limits, and state transitions server-side.
- Never store payment passwords, OTPs, card data, or bank login details.
- Do not treat a screenshot or user-entered reference as proof of payment; the receiving-account statement is authoritative.
- Keep audit logs for create, submit, approve, reject, and bonus calculation.
- Keep KXP and VIP entitlements separate. Direct VIP purchase remains on the existing payment-order path; wallet VIP remains on the existing atomic wallet-purchase path.

## Release gates
- Configure and verify the receiving account details through the responsible adult/business operator.
- Apply the new database migration only after the manual endpoints and tests are merged.
- Test duplicate approval, wrong amount, reused reference, expired request, rejected request, account isolation, insufficient balance, bonus boundary values, and concurrent approvals.
- Test native Android on device, including logout/account switching and network retry.
- Publish clear price, bonus, expiry, refund/cancellation, and support terms. Production operation requires appropriate adult/business oversight and review of Indonesian payment, consumer-protection, privacy, and tax obligations.

## Current implementation status
This document records the selected manual workflow and integration contract. The current main branch still contains the Midtrans implementation; manual API, admin reconciliation UI, and Android manual-transfer UI are not yet implemented by this design document.
