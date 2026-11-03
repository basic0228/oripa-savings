package local.oripa.kftc.common;

import com.fasterxml.jackson.annotation.JsonIgnoreType;

@JsonIgnoreType
public final class SecretValue {
    private final String value;
    private SecretValue(String value) { this.value = value; }
    public static SecretValue of(String value) {
        if (value == null || value.isBlank() || value.length() > 32768 || value.chars().anyMatch(c -> c < 32 || c == 127))
            throw KftcFailure.invalidRequest();
        return new SecretValue(value);
    }
    /** Only for transport/crypto code; never log this result. */
    public String reveal() { return value; }
    @Override public String toString() { return "[REDACTED]"; }
}
