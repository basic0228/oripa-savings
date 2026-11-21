package local.oripa;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Offline policy for a future, explicitly approved account-registration adapter.
 * Not a Spring bean or live gateway; no calls, persistence, credentials or transfer authority.
 */
final class ProductionAccountLinkBoundary {
  private static final Set<String> ACCOUNT_SCOPES=Set.of("login","inquiry");
  enum Environment { PRODUCTION, SANDBOX }
  enum Ownership { VERIFIED_SAME_PERSON, UNKNOWN, DIFFERENT }

  /** An operator-reviewed registration, not a browser or provider-response boolean. */
  record ApprovedRegistration(UUID clientBinding, URI callback, Instant validUntil) {
    @Override public String toString(){return "ApprovedRegistration[REDACTED]";}
  }
  /** Server-side immutable intent, independently checked/consumed once by the caller. */
  record Intent(UUID id, UUID owner, UUID sessionBinding, UUID clientBinding, URI callback, Instant expiresAt) {
    @Override public String toString(){return "AccountLinkIntent[REDACTED]";}
  }
  /** Evidence from a future trusted provider adapter; only opaque internal references. */
  record Evidence(UUID intentId, Environment environment, UUID clientBinding, UUID providerSubject,
                  UUID registrationSubject, UUID registeredAccount, Set<String> scopes,
                  Ownership ownership, Instant expiresAt) {
    Evidence { scopes=scopes==null?Set.of():Set.copyOf(scopes); }
    @Override public String toString(){return "AccountLinkEvidence[REDACTED]";}
  }

  static boolean ready(ApprovedRegistration approved,Instant now){
    return approved!=null&&now!=null&&approved.clientBinding()!=null&&isCallback(approved.callback())
        &&approved.validUntil()!=null&&now.isBefore(approved.validUntil());
  }

  static boolean accepts(ApprovedRegistration approved,Intent intent,Evidence proof,
                         UUID authenticatedOwner,UUID currentSessionBinding,URI callback,Instant now){
    return ready(approved,now)&&intent!=null&&proof!=null
        &&authenticatedOwner!=null&&authenticatedOwner.equals(intent.owner())
        &&currentSessionBinding!=null&&currentSessionBinding.equals(intent.sessionBinding())
        &&intent.id()!=null&&intent.id().equals(proof.intentId())
        &&approved.clientBinding().equals(intent.clientBinding())
        &&approved.clientBinding().equals(proof.clientBinding())
        &&sameCallback(approved.callback(),intent.callback())&&sameCallback(approved.callback(),callback)
        &&intent.expiresAt()!=null&&now.isBefore(intent.expiresAt())
        &&proof.environment()==Environment.PRODUCTION
        &&proof.providerSubject()!=null&&proof.providerSubject().equals(proof.registrationSubject())
        &&proof.registeredAccount()!=null&&ACCOUNT_SCOPES.equals(proof.scopes())
        &&proof.ownership()==Ownership.VERIFIED_SAME_PERSON
        &&proof.expiresAt()!=null&&now.isBefore(proof.expiresAt());
  }

  private static boolean sameCallback(URI expected,URI presented){
    return isCallback(presented)&&Objects.equals(expected.toASCIIString(),presented.toASCIIString());
  }

  private static boolean isCallback(URI uri){
    return uri!=null&&"https".equals(uri.getScheme())&&uri.getHost()!=null
        &&(uri.getPort()==-1||uri.getPort()==443)&&uri.getRawUserInfo()==null
        &&uri.getRawQuery()==null&&uri.getRawFragment()==null
        &&uri.getRawPath()!=null&&uri.getRawPath().startsWith("/")&&uri.getRawPath().length()>1
        &&uri.normalize().equals(uri);
  }
}

