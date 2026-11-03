package local.oripa.kftc.account;

import java.util.List;
import local.oripa.kftc.common.*;

/** No endpoint or JSON field names are guessed for the unpublished management contract. */
public final class KftcAccountApi {
    public List<Account> list(SecretValue accessToken) {
        return profile(accessToken).accounts();
    }
    public Profile profile(SecretValue accessToken) {
        KftcOperation.ACCOUNT_LIST.requireExecutableContract();throw KftcFailure.invalidResponse();
    }
    /** Internal normalized identity, not an assumed provider JSON schema. */
    public record Profile(String subject,List<Account> accounts) {
        public Profile { KftcValues.text(subject,256);accounts=List.copyOf(accounts); }
        @Override public String toString() { return "KftcAccountProfile[REDACTED]"; }
    }
    public record Account(SecretValue reference,String bankCode,String bankName,String label,String mask) {
        public Account {
            KftcValues.fintech(reference.reveal());KftcValues.pattern(bankCode,"[0-9]{3}");
            KftcValues.text(bankName,80);KftcValues.text(label,100);mask=KftcValues.mask(mask);
        }
        @Override public String toString() { return "KftcAccount[REDACTED]"; }
    }
}
