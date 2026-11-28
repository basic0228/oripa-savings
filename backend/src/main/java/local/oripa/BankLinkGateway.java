package local.oripa;

import java.util.*;
import local.oripa.kftc.balance.KftcBalanceApi;
import local.oripa.kftc.transaction.KftcTransactionApi;
import static local.oripa.Api.*;

/** Account-authorisation port only. It intentionally has no transfer capability. */
interface BankLinkGateway {
 record RemoteAccount(String reference,String bankCode,String bankName,String label,String mask,boolean transferAgreed){RemoteAccount(String reference,String bankCode,String bankName,String label,String mask){this(reference,bankCode,bankName,label,mask,false);}@Override public String toString(){return "LinkedAccount[REDACTED]";}}
 record Grant(String subject,String credential,List<RemoteAccount> accounts){@Override public String toString(){return "BankGrant[REDACTED]";}}
 record Renewal(String subject,String credential,boolean transferAuthorized){@Override public String toString(){return "BankRenewal[REDACTED]";}}
 String provider();
 String environment();
 boolean available();
 String authorize(String state,String callback);
 Grant exchange(String code,String callback);
 default String authorizeConsent(String state,String callback){throw UnconfiguredBankLinkGateway.unavailable();}
 default boolean sandboxTransferActionsEnabled(){return transferConsentEnabled();}
 default boolean refreshAvailable(){return false;}
 default boolean transferConsentEnabled(){return false;}
 default boolean renewAvailable(){return false;}
 default Renewal renew(String credential){throw UnconfiguredBankLinkGateway.unavailable();}
 default boolean registrationAvailable(){return false;}
 default local.oripa.kftc.account.KftcRegistrationApi.Registration registration(String credential,String reference){throw UnconfiguredBankLinkGateway.unavailable();}
 default Grant refresh(String credential){throw UnconfiguredBankLinkGateway.unavailable();}
 /** Must revoke this account at the provider; throwing leaves a retryable REVOKING record. */
 void unlink(String credential,String accountReference,String operationId);
 default boolean queriesAvailable(){return false;}
 default KftcBalanceApi.Balance balance(String credential,String reference){throw UnconfiguredBankLinkGateway.unavailable();}
 default KftcTransactionApi.Page transactions(String credential,String reference,java.time.LocalDate from,java.time.LocalDate to,String direction,String trace){throw UnconfiguredBankLinkGateway.unavailable();}
}

class UnconfiguredBankLinkGateway implements BankLinkGateway {
 public String provider(){return "UNCONFIGURED";}
 public String environment(){return "DISABLED";}
 public boolean available(){return false;}
 public String authorize(String state,String callback){throw unavailable();}
 public Grant exchange(String code,String callback){throw unavailable();}
 public void unlink(String credential,String reference,String operationId){throw unavailable();}
 static Fault unavailable(){return fault(503,"BANK_LINK_NOT_CONFIGURED","실제 계좌 연결 서비스를 준비하고 있어요.","NONE");}
}
