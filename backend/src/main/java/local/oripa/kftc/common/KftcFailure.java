package local.oripa.kftc.common;

/** Never includes a provider body, URL, credential or account identifier. */
public final class KftcFailure extends RuntimeException {
    public enum Reason { DISABLED, SPECIFICATION_REQUIRED, TRANSFER_DISABLED, INVALID_REQUEST,
        INVALID_RESPONSE, HTTP_REJECTED, API_REJECTED, BANK_REJECTED, TIMEOUT, NETWORK, INTERRUPTED }
    private final Reason reason;
    private final String providerCode,bankCode;
    public KftcFailure(Reason reason) { this(reason,null,null); }
    public KftcFailure(Reason reason,String providerCode,String bankCode) { super("KFTC_" + reason.name()); this.reason = reason;this.providerCode=providerCode!=null&&providerCode.matches("[A-Z0-9]{5}")?providerCode:null;this.bankCode=bankCode!=null&&bankCode.matches("[0-9]{3}")?bankCode:null; }
    public Reason reason() { return reason; }
    public String providerCode(){return providerCode;}
    public String bankCode(){return bankCode;}
    public static KftcFailure invalidRequest() { return new KftcFailure(Reason.INVALID_REQUEST); }
    public static KftcFailure invalidResponse() { return new KftcFailure(Reason.INVALID_RESPONSE); }
}
