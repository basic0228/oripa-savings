# Testbed withdrawal consent

The savings settings page is for choosing where money will come from and where it will be saved. Balance, transaction history, and consent are managed separately under linked accounts.

The withdrawal consent entry sends the selected account ID when starting OAuth. The server binds that ID to the existing user, session, callback origin, and one-time intent. A callback succeeds only when the provider confirms the transfer scope and consent for that same account. Cancelling or selecting a different account does not mark the intended account as consented.

For a permitted financial testbed, set ORIPA_KFTC_SANDBOX_CONSENT_ENABLED=true only after confirming the provider allows the client to request transfer consent. The switch defaults off. On the public app host, the existing test-member allowlist, registered HTTPS callback restriction, and ban on sandbox transfer actions still apply. Leave ORIPA_KFTC_SANDBOX_TRANSFERS_ENABLED and ALLOW_LIVE_TRANSFERS off for consent-only testing. Do not test with actual financial identifiers or enable live transfers to exercise this screen. The new nullable consent intent field is added by Flyway migration V25 for local runs and V28 for the Railway public profile.

Fixture verification: run npm run build:server, then node tests/bank-settings-browser.mjs. The browser test simulates the provider and does not send a real request to KFTC.
