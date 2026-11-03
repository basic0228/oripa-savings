package local.oripa.kftc.account;

import java.util.List;
import local.oripa.kftc.common.*;

/** No endpoint or JSON field names are guessed for the unpublished management contract. */
public final class KftcAccountApi {
    public List<Account> list(SecretValue accessToken) {
        KftcOperation.ACCOUNT_LIST.requireExecutableContract();throw KftcFailure.invalidResponse();
    }
    public record Account(SecretValue reference,String bankCode,String bankName,String label,String mask) {
        public Account {
            KftcValues.fintech(reference.reveal());KftcValues.pattern(bankCode,"[0-9]{3}");
            KftcValues.text(bankName,80);KftcValues.text(label,100);mask=KftcValues.mask(mask);
        }
        @Override public String toString() { return "KftcAccount[REDACTED]"; }
    }
}
