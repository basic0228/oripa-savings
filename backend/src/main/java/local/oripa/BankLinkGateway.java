package local.oripa;

import java.util.*;
import org.springframework.stereotype.Component;
import static local.oripa.Api.*;

/** Account-authorisation port only. It intentionally has no transfer capability. */
interface BankLinkGateway {
 record RemoteAccount(String reference,String bankCode,String bankName,String label,String mask){}
 record Grant(String subject,String credential,List<RemoteAccount> accounts){}
 String provider();
 String environment();
 boolean available();
 String authorize(String state,String callback);
 Grant exchange(String code,String callback);
 /** Must revoke this account at the provider; throwing leaves a retryable REVOKING record. */
 void unlink(String credential,String accountReference,String operationId);
}

@Component
class UnconfiguredBankLinkGateway implements BankLinkGateway {
 public String provider(){return "UNCONFIGURED";}
 public String environment(){return "DISABLED";}
 public boolean available(){return false;}
 public String authorize(String state,String callback){throw unavailable();}
 public Grant exchange(String code,String callback){throw unavailable();}
 public void unlink(String credential,String reference,String operationId){throw unavailable();}
 static Fault unavailable(){return fault(503,"BANK_LINK_NOT_CONFIGURED","실제 계좌 연결 서비스를 준비하고 있어요.","NONE");}
}
