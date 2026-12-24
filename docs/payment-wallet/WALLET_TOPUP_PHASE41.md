# KeeyX Wallet Top-up — Phase 41 (provider flow superseded)

The original Phase 41 used Midtrans Snap for Wallet top-ups. New requests now use manual bank
transfer and admin verification under Phase 46. Historical Midtrans rows remain readable for
compatibility, but the app no longer creates new Midtrans Wallet top-up orders.

Wallet balances and the ledger remain server-authoritative. VIP purchases from Wallet still debit
the balance and grant VIP atomically. Wallet balance is internal app credit, not cash and not
withdrawable. New credits use the approved manual review flow.
