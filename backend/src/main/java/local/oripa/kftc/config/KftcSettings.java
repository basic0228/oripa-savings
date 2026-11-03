package local.oripa.kftc.config;

import local.oripa.kftc.common.*;
import org.springframework.core.env.Environment;

public final class KftcSettings {
    private final boolean sandboxQueriesEnabled;
    private final SecretValue clientId, clientSecret;
    public KftcSettings(Environment env) {
        String mode=env.getProperty("ORIPA_KFTC_ENVIRONMENT","DISABLED");
        String enabled=env.getProperty("ORIPA_KFTC_SANDBOX_QUERIES_ENABLED","false");
        if(!java.util.Set.of("DISABLED","SANDBOX").contains(mode)||!java.util.Set.of("true","false").contains(enabled))throw KftcFailure.invalidRequest();
        clientId=secret(env.getProperty("ORIPA_KFTC_CLIENT_ID",""));
        clientSecret=secret(env.getProperty("ORIPA_KFTC_CLIENT_SECRET",""));
        sandboxQueriesEnabled=enabled.equals("true");
        if(sandboxQueriesEnabled&&(!mode.equals("SANDBOX")||!credentialsConfigured()))throw KftcFailure.invalidRequest();
    }
    private static SecretValue secret(String value) { return value.isBlank()?null:SecretValue.of(value); }
    public boolean sandboxQueriesEnabled() { return sandboxQueriesEnabled; }
    public boolean credentialsConfigured() { return clientId!=null&&clientSecret!=null; }
    public SecretValue clientId() { requireCredentials();return clientId; }
    public SecretValue clientSecret() { requireCredentials();return clientSecret; }
    private void requireCredentials() { if(!credentialsConfigured())throw new KftcFailure(KftcFailure.Reason.DISABLED); }
    @Override public String toString() { return "KftcSettings[queriesEnabled="+sandboxQueriesEnabled+", credentialsConfigured="+credentialsConfigured()+"]"; }
}
