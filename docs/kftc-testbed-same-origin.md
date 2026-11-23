# Hosted KFTC testbed: account connection and inquiry only

KFTC SANDBOX is the external provider's testbed. It is distinct from the local
TEST fixture and from real open banking. The browser does not use the public
QA build switch to display a server-authorized testbed account. It only accepts
the testbed authorization host for a SANDBOX state.

The hosted case is closed unless all existing server-side KFTC testbed credentials
and account-link gates are ready, the request is authenticated as a configured
test member, the exact HTTPS callback URI is on the operator-confirmed list,
and sandbox transfer consent is off. Leave live transfer, provider transfer and
local fixture flags off. Account inquiry remains independently controlled by
the existing sandbox query gate. Account ownership checks continue to apply.
Nothing is enabled by setting a value in the client build.

Only add addresses after verifying the exact redirect URI in the KFTC testbed setup.
In the [KFTC developer starter guide](https://developers.kftc.or.kr/dev/starter/starter), the relevant setting is My Page > API Key Management > Callback URL (Redirect URL). Add the new URI alongside the existing approved entry; do not remove the legacy entry or rotate credentials solely for this change.
Set the non-secret server variables:

- `ORIPA_KFTC_SANDBOX_REGISTERED_CALLBACK_URIS`: comma-separated verified callback URIs for hosts already approved by the app runtime. Either the old Railway host or the custom host can be used independently. Do not add an unverified URI. The custom host URI is `https://bitstobinder.com/api/v1/bank-links/callback`.
- `ORIPA_KFTC_SANDBOX_MEMBER_IDS`: comma-separated existing app test-member UUIDs, found through authorized app administration. No publicly documented fixture account or shared test login is added.

Keep app registration/transfer and account-query permissions separate. Both begin
and complete requests require the same HTTPS host and exact Origin, in addition
to normal CSRF and authenticated-session safeguards. The KFTC browser callback
is a top-level navigation; it may omit the Origin and session cookie. The callback
can consume only a state issued for its registered host, and the completion
ticket can be redeemed only from the original host and session. No cross-domain
session sharing or provider redirect fallback is used.

A deployment will not complete pre-existing hosted KFTC flows already in progress
using the old state format. Let those ten-minute intents expire naturally, or
ask testers to restart their account connection. No database migration is needed.
