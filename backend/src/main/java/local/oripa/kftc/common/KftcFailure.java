package local.oripa.kftc.common;

/** Never includes a provider body, URL, credential or account identifier. */
public final class KftcFailure extends RuntimeException {
    public enum Reason { DISABLED, SPECIFICATION_REQUIRED, TRANSFER_DISABLED, INVALID_REQUEST,
        INVALID_RESPONSE, HTTP_REJECTED, API_REJECTED, BANK_REJECTED, TIMEOUT, NETWORK, INTERRUPTED }
    private final Reason reason;
    public KftcFailure(Reason reason) { super("KFTC_" + reason.name()); this.reason = reason; }
    public Reason reason() { return reason; }
    public static KftcFailure invalidRequest() { return new KftcFailure(Reason.INVALID_REQUEST); }
    public static KftcFailure invalidResponse() { return new KftcFailure(Reason.INVALID_RESPONSE); }
}
