# Production account authorization readiness (not active)

Baseline: current live 7332406, Railway public MOCK. No routes or beans use the new policy. There is no live gateway, production consent handling, or withdrawal/deposit support in this branch. Existing sandbox and local test guards stay unchanged.

## Verified public protocol

- [KFTC Open Banking OAuth](https://developers.kftc.or.kr/dev/openapi/open-banking/oauth): authorization-code consent and account registration take place via KFTC. The service does not collect real account numbers or bank login credentials. The returned account reference is scoped to the authorized KFTC app and user.
- [KFTC developer starter](https://developers.kftc.or.kr/dev/starter/starter): apply for the relevant service, verify rights and register callback URL. Developer portal access, sandbox access and published documents do not grant production rights by themselves.
- Scope of the first reviewed adapter is login and inquiry only. Do not request transfer permission, call payment APIs, or treat account registration as authorization to transfer.

## Before wiring a production adapter

1. Obtain the application's approved production service and permitted auth/account-list contract, exact registered HTTPS callback, production credential references in approved storage, and owner-verification requirements. Do not assume a matching name/email or mere possession of an app session proves both identities belong to one person. Document legal/privacy and operational review separately.
2. A server-side approval record and dedicated production adapter must fail closed by default. Callback/state/session/member binding, environment and registered-client identity must all agree. Validate the provider account registration against the same subject and independently verified app-to-bank person binding. Keep account metadata server-side, store only required masked metadata and encrypted/opaque protected identifiers. Short-lived codes and tokens must not occur in application logs or browser storage.
3. Lock and consume the one-time intent atomically before persistence. Expiry, lost session, state mismatch, revoked consent, wrong or unresolved owner, replay, and partial provider failures must not create a linked account. Add repository/concurrency tests to prove it; the pure policy tests do not exercise storage or OAuth exchanges.
4. Keep demo/sandbox data namespaces separate. On a future approval, start with controlled account-registration build and redacted readiness, tested entirely without real bank movement. Validate emergency disable and re-auth/unlink/revoke before production. Enablement is a separate reviewed release, not inferred from this branch.
5. Transfer requires separate provider permissions, contract, explicit user consent and per-operation authorization. A future transfer service must prove both own distinct eligible accounts, durable idempotency, separate debit/credit confirmation and reconciliation, and must never award a card or count savings on an unresolved credit. This branch does not implement or change that flow.

