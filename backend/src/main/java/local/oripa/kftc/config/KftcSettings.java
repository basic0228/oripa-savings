package local.oripa.kftc.config;

import local.oripa.kftc.common.*;
import org.springframework.core.env.Environment;

public final class KftcSettings {
    private final boolean sandboxQueriesEnabled;
    private final boolean bankLinksEnabled;
    private final boolean sandboxTransfersEnabled;
    private final boolean sandboxConsentEnabled;
    private final SecretValue sandboxContract;
    private final boolean recipientChecks;
    private final String transactionPrefix;
    private final SecretValue clientId, clientSecret;
    public KftcSettings(Environment env) {
        String mode=env.getProperty("ORIPA_KFTC_ENVIRONMENT","DISABLED");
        String enabled=env.getProperty("ORIPA_KFTC_SANDBOX_QUERIES_ENABLED","false");
        String links=env.getProperty("ORIPA_KFTC_BANK_LINK_ENABLED","false");
        String transfers=env.getProperty("ORIPA_KFTC_SANDBOX_TRANSFERS_ENABLED","false");
        String consent=env.getProperty("ORIPA_KFTC_SANDBOX_CONSENT_ENABLED","false");
        if(!java.util.Set.of("true","false").contains(consent))throw KftcFailure.invalidRequest();
        sandboxConsentEnabled=consent.equals("true");
        String recipient=env.getProperty("ORIPA_KFTC_SANDBOX_RECIPIENT_CHECKS_ENABLED","false");if(!java.util.Set.of("true","false").contains(recipient))throw KftcFailure.invalidRequest();recipientChecks="true".equals(recipient);
        if(!java.util.Set.of("DISABLED","SANDBOX").contains(mode)||!java.util.Set.of("true","false").contains(enabled)||!java.util.Set.of("true","false").contains(links)||!java.util.Set.of("true","false").contains(transfers))throw KftcFailure.invalidRequest();
        clientId=secret(env.getProperty("ORIPA_KFTC_CLIENT_ID",""));
        clientSecret=secret(env.getProperty("ORIPA_KFTC_CLIENT_SECRET",""));
        sandboxQueriesEnabled=enabled.equals("true");
        bankLinksEnabled=links.equals("true");
        sandboxTransfersEnabled=transfers.equals("true");
        sandboxContract=secret(env.getProperty("ORIPA_KFTC_SANDBOX_CONTRACT_ACCOUNT","").trim());
        if(sandboxContract!=null)KftcValues.pattern(sandboxContract.reveal(),"[0-9]{1,16}");
        transactionPrefix=env.getProperty("ORIPA_KFTC_BANK_TRAN_PREFIX","");
        if(!transactionPrefix.isBlank())KftcValues.pattern(transactionPrefix,"[A-Za-z0-9]{11}");
        if((sandboxQueriesEnabled||bankLinksEnabled||sandboxTransfersEnabled||sandboxConsentEnabled)&&(!mode.equals("SANDBOX")||!credentialsConfigured()))throw KftcFailure.invalidRequest();
    }
    private static SecretValue secret(String value) { return value.isBlank()?null:SecretValue.of(value); }
    public boolean sandboxQueriesEnabled() { return sandboxQueriesEnabled; }
    public boolean bankLinksEnabled() { return bankLinksEnabled; }
    public boolean sandboxTransfersEnabled() { return sandboxTransfersEnabled&&bankLinksEnabled; }
    public boolean sandboxConsentEnabled() { return bankLinksEnabled&&sandboxConsentEnabled; }
    public boolean sandboxTransfersReady() { return sandboxTransfersEnabled()&&sandboxContract!=null&&transactionPrefixConfigured(); }
    public boolean recipientChecksEnabled(){return recipientChecks&&sandboxTransfersReady();}
    public SecretValue sandboxContract() { if(!sandboxTransfersReady())throw new KftcFailure(KftcFailure.Reason.DISABLED);return sandboxContract; }
    public boolean transactionPrefixConfigured() { return !transactionPrefix.isBlank(); }
    public String transactionPrefix() { if(!transactionPrefixConfigured())throw new KftcFailure(KftcFailure.Reason.DISABLED);return transactionPrefix; }
    public boolean credentialsConfigured() { return clientId!=null&&clientSecret!=null; }
    public SecretValue clientId() { requireCredentials();return clientId; }
    public SecretValue clientSecret() { requireCredentials();return clientSecret; }
    private void requireCredentials() { if(!credentialsConfigured())throw new KftcFailure(KftcFailure.Reason.DISABLED); }
    @Override public String toString() { return "KftcSettings[queriesEnabled="+sandboxQueriesEnabled+", credentialsConfigured="+credentialsConfigured()+"]"; }
}
