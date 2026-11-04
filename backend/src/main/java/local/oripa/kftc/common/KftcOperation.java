package local.oripa.kftc.common;

/** Evidence status is code-owned, never enabled by an environment-variable override. */
public enum KftcOperation {
    AUTHORIZE("GET", "/oauth/2.0/authorize", Evidence.PUBLIC_MANAGEMENT),
    TOKEN("POST", "/oauth/2.0/token", Evidence.PUBLIC_MANAGEMENT),
    ACCOUNT_LIST("GET", "/v2.0/user/me", Evidence.PUBLIC_MANAGEMENT),
    REGISTERED_ACCOUNTS("GET", "/v2.0/account/list", Evidence.PUBLIC_MANAGEMENT),
    RECIPIENT("POST", "/v2.0/inquiry/receive", Evidence.PUBLIC_RECIPIENT),
    ACCOUNT_UNLINK("POST", "/v2.0/account/cancel", Evidence.PUBLIC_MANAGEMENT),
    BALANCE("GET", "/v2.0/account/balance/fin_num", Evidence.PUBLIC_READ),
    TRANSACTIONS("GET", "/v2.0/account/transaction_list/fin_num", Evidence.PUBLIC_READ),
    TRANSFER_RESULT("POST", "/v2.0/transfer/result", Evidence.PUBLIC_TRANSFER),
    DEPOSIT("POST", "/v2.0/transfer/deposit/fin_num", Evidence.PUBLIC_TRANSFER),
    WITHDRAW("POST", "/v2.0/transfer/withdraw/fin_num", Evidence.PUBLIC_TRANSFER);

    public enum Evidence { OAUTH_STANDARD_ONLY, MISSING, PUBLIC_READ, PUBLIC_MANAGEMENT, PUBLIC_TRANSFER, PUBLIC_RECIPIENT }
    private final String method, path;
    private final Evidence evidence;
    KftcOperation(String method, String path, Evidence evidence) { this.method=method;this.path=path;this.evidence=evidence; }
    public String method() { return method; }
    public String path() { return path; }
    public Evidence evidence() { return evidence; }
    public void requireExecutableContract() {
        if (evidence == Evidence.PUBLIC_TRANSFER) throw new KftcFailure(KftcFailure.Reason.TRANSFER_DISABLED);
        if (evidence != Evidence.PUBLIC_READ && evidence != Evidence.PUBLIC_MANAGEMENT) throw new KftcFailure(KftcFailure.Reason.SPECIFICATION_REQUIRED);
    }
}
