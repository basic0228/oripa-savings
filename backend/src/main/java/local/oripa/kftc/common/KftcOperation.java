package local.oripa.kftc.common;

/** Evidence status is code-owned, never enabled by an environment-variable override. */
public enum KftcOperation {
    AUTHORIZE("GET", "/oauth/2.0/authorize", Evidence.OAUTH_STANDARD_ONLY),
    TOKEN("POST", "/oauth/2.0/token", Evidence.OAUTH_STANDARD_ONLY),
    ACCOUNT_LIST(null, null, Evidence.MISSING),
    ACCOUNT_UNLINK(null, null, Evidence.MISSING),
    BALANCE("GET", "/v2.0/account/balance/fin_num", Evidence.PUBLIC_READ),
    TRANSACTIONS("GET", "/v2.0/account/transaction_list/fin_num", Evidence.PUBLIC_READ),
    DEPOSIT("POST", "/v2.0/transfer/deposit/fin_num", Evidence.PUBLIC_TRANSFER),
    WITHDRAW("POST", "/v2.0/transfer/withdraw/fin_num", Evidence.PUBLIC_TRANSFER);

    public enum Evidence { OAUTH_STANDARD_ONLY, MISSING, PUBLIC_READ, PUBLIC_TRANSFER }
    private final String method, path;
    private final Evidence evidence;
    KftcOperation(String method, String path, Evidence evidence) { this.method=method;this.path=path;this.evidence=evidence; }
    public String method() { return method; }
    public String path() { return path; }
    public Evidence evidence() { return evidence; }
    public void requireExecutableContract() {
        if (evidence == Evidence.PUBLIC_TRANSFER) throw new KftcFailure(KftcFailure.Reason.TRANSFER_DISABLED);
        if (evidence != Evidence.PUBLIC_READ) throw new KftcFailure(KftcFailure.Reason.SPECIFICATION_REQUIRED);
    }
}
