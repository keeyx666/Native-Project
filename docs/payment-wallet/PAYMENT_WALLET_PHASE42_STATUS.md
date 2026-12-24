# Phase 42 status — updated by Phase 46

The Android Wallet screen and API client use manual top-up requests. Users see the bank destination
configured by the server, submit amount, payer name, and bank transaction reference, then see
pending status until admin review. The app never credits balance locally. Wallet balance/history
remain server-authoritative; VIP purchases continue through the existing Wallet API.
