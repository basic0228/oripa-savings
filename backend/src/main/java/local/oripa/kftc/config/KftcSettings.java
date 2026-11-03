package local.oripa.kftc.config;

import local.oripa.kftc.common.*;
import org.springframework.core.env.Environment;

public final class KftcSettings {
    private final boolean sandboxQueriesEnabled;
    private final boolean bankLinksEnabled;
    private final String transactionPrefix;
    private final SecretValue clientId, clientSecret;
    public KftcSettings(Environment env) {
        String mode=env.getProperty("ORIPA_KFTC_ENVIRONMENT","DISABLED");
        String enabled=env.getProperty("ORIPA_KFTC_SANDBOX_QUERIES_ENABLED","false");
        String links=env.getProperty("ORIPA_KFTC_BANK_LINK_ENABLED","false");
        if(!java.util.Set.of("DISABLED","SANDBOX").contains(mode)||!java.util.Set.of("true","false").contains(enabled)||!java.util.Set.of("true","false").contains(links))throw KftcFailure.invalidRequest();
        clientId=secret(env.getProperty("ORIPA_KFTC_CLIENT_ID",""));
        clientSecret=secret(env.getProperty("ORIPA_KFTC_CLIENT_SECRET",""));
        sandboxQueriesEnabled=enabled.equals("true");
        bankLinksEnabled=links.equals("true");
        transactionPrefix=env.getProperty("ORIPA_KFTC_BANK_TRAN_PREFIX","");
        if(!transactionPrefix.isBlank())KftcValues.pattern(transactionPrefix,"[A-Za-z0-9]{11}");
        if((sandboxQueriesEnabled||bankLinksEnabled)&&(!mode.equals("SANDBOX")||!credentialsConfigured()))throw KftcFailure.invalidRequest();
    }
    private static SecretValue secret(String value) { return value.isBlank()?null:SecretValue.of(value); }
    public boolean sandboxQueriesEnabled() { return sandboxQueriesEnabled; }
    public boolean bankLinksEnabled() { return bankLinksEnabled; }
    public boolean transactionPrefixConfigured() { return !transactionPrefix.isBlank(); }
    public String transactionPrefix() { if(!transactionPrefixConfigured())throw new KftcFailure(KftcFailure.Reason.DISABLED);return transactionPrefix; }
    public boolean credentialsConfigured() { return clientId!=null&&clientSecret!=null; }
    public SecretValue clientId() { requireCredentials();return clientId; }
    public SecretValue clientSecret() { requireCredentials();return clientSecret; }
    private void requireCredentials() { if(!credentialsConfigured())throw new KftcFailure(KftcFailure.Reason.DISABLED); }
    @Override public String toString() { return "KftcSettings[queriesEnabled="+sandboxQueriesEnabled+", credentialsConfigured="+credentialsConfigured()+"]"; }
}
