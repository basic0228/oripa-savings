/**
 * Internal KFTC Open Banking API modules.
 *
 * <p>auth/token prepare standard OAuth messages; account/unlink expose explicit
 * specification-required failures until the provider contract is available.
 * balance/transaction implement the published read contracts. deposit/withdraw
 * prepare and validate published fintech-number messages but cannot execute
 * transfers. config/http/common provide disabled-by-default, sandbox-only I/O.
 *
 * <p>These clients do not select accounts, persist credentials, move money,
 * update the MOCK ledger, or grant cards. Business ownership and encrypted
 * persistence remain responsibilities of the existing account-link service.
 */
package local.oripa.kftc;
