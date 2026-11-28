package local.oripa;

import java.net.URI;
import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.*;
import local.oripa.kftc.account.KftcAccountApi;
import local.oripa.kftc.account.KftcRegistrationApi;
import local.oripa.kftc.auth.KftcAuthorizationApi;
import local.oripa.kftc.balance.KftcBalanceApi;
import local.oripa.kftc.common.*;
import local.oripa.kftc.config.KftcSettings;
import local.oripa.kftc.token.KftcTokenApi;
import local.oripa.kftc.transaction.KftcTransactionApi;
import local.oripa.kftc.unlink.KftcUnlinkApi;

@Configuration(proxyBeanMethods=false)
class BankLinkConfiguration {
 @Bean BankLinkGateway bankLinkGateway(KftcSettings settings,KftcAuthorizationApi auth,KftcTokenApi token,
     KftcAccountApi account,KftcUnlinkApi unlink,KftcBalanceApi balance,KftcTransactionApi transactions,ObjectMapper json,KftcRegistrationApi registrations){
  return new KftcBankLinkGateway(settings,auth,token,account,unlink,balance,transactions,json,Clock.systemUTC(),registrations);
 }
}

/** KFTC official v3.3.6 account registration adapter; fixed sandbox host, no transfers. */
final class KftcBankLinkGateway implements BankLinkGateway {
 private final KftcSettings settings;private final KftcAuthorizationApi auth;private final KftcTokenApi token;
 private final KftcAccountApi account;private final KftcUnlinkApi unlink;private final KftcBalanceApi balance;
 private final KftcTransactionApi transactions;private final ObjectMapper json;private final Clock clock;
 private final KftcRegistrationApi registrations;
 private final SecureRandom random=new SecureRandom();
 KftcBankLinkGateway(KftcSettings settings,KftcAuthorizationApi auth,KftcTokenApi token,KftcAccountApi account,
     KftcUnlinkApi unlink,KftcBalanceApi balance,KftcTransactionApi transactions,ObjectMapper json,Clock clock){
  this(settings,auth,token,account,unlink,balance,transactions,json,clock,null);
 }
 KftcBankLinkGateway(KftcSettings settings,KftcAuthorizationApi auth,KftcTokenApi token,KftcAccountApi account,KftcUnlinkApi unlink,KftcBalanceApi balance,KftcTransactionApi transactions,ObjectMapper json,Clock clock,KftcRegistrationApi registrations){
  this.settings=settings;this.auth=auth;this.token=token;this.account=account;this.unlink=unlink;this.balance=balance;this.transactions=transactions;this.json=json;this.clock=clock;
  this.registrations=registrations;
 }
 boolean contractsReady(){try{for(var op:List.of(KftcOperation.AUTHORIZE,KftcOperation.TOKEN,KftcOperation.ACCOUNT_LIST,KftcOperation.ACCOUNT_UNLINK))op.requireExecutableContract();return true;}catch(KftcFailure ignored){return false;}}
 public boolean available(){return settings.bankLinksEnabled()&&contractsReady();}
 public String provider(){return available()?"KFTC":"UNCONFIGURED";}
 public String environment(){return available()?"SANDBOX":"DISABLED";}
 public boolean queriesAvailable(){return available()&&settings.sandboxQueriesEnabled()&&settings.transactionPrefixConfigured();}
 public boolean refreshAvailable(){return available();}
 public boolean transferConsentEnabled(){return available()&&(settings.sandboxConsentEnabled()||settings.sandboxTransfersEnabled());}
 public boolean renewAvailable(){return available();}
 public boolean registrationAvailable(){return queriesAvailable()&&registrations!=null;}
 public KftcRegistrationApi.Registration registration(String credential,String reference){if(!registrationAvailable())throw new KftcFailure(KftcFailure.Reason.DISABLED);var result=registrations.read(usable(credential),subject(credential),SecretValue.of(reference));if(result==null)throw Api.fault(404,"BANK_REGISTRATION_NOT_FOUND","금융결제원 등록 정보를 찾지 못했어요. 계좌를 다시 연결해 주세요.","RECONNECT_ACCOUNT");return result;}
 public Renewal renew(String credential){
  ready();try{var stored=json.readTree(credential);String refresh=KftcResponses.text(stored,"refresh",400);if(refresh.isBlank())throw Api.fault(422,"BANK_REAUTH_REQUIRED","다시 본인 인증하여 계좌를 연결해 주세요.","RECONNECT_ACCOUNT");
   var renewed=token.refresh(SecretValue.of(refresh),clock.instant());if(!renewed.subject().reveal().equals(subject(credential).reveal())||!renewed.scopes().containsAll(Set.of("login","inquiry")))throw KftcFailure.invalidResponse();
   if(renewed.refreshToken()==null)renewed=new KftcTokenApi.Tokens(renewed.accessToken(),SecretValue.of(refresh),renewed.expiresAt(),renewed.scopes(),renewed.subject());
   return new Renewal(renewed.subject().reveal(),encode(renewed),renewed.scopes().contains("transfer"));
  }catch(Api.Fault e){throw e;}catch(Exception ignored){throw Api.fault(422,"BANK_REAUTH_REQUIRED","인증을 갱신하지 못했어요. 계좌 연결하기에서 다시 본인 인증해 주세요.","RECONNECT_ACCOUNT");}
 }
 private void ready(){if(!available())throw new KftcFailure(KftcFailure.Reason.SPECIFICATION_REQUIRED);}
 public String authorize(String state,String callback){ready();return auth.authorize(URI.create(callback),state,settings.sandboxTransfersEnabled()?Set.of("login","inquiry","transfer"):Set.of("login","inquiry")).toASCIIString();}
 public boolean sandboxTransferActionsEnabled(){return settings.sandboxTransfersEnabled();}
 public String authorizeConsent(String state,String callback){ready();if(!transferConsentEnabled())throw UnconfiguredBankLinkGateway.unavailable();return auth.authorize(URI.create(callback),state,Set.of("login","inquiry","transfer")).toASCIIString();}
 public Grant exchange(String code,String callback){
  ready();var tokens=token.exchange(SecretValue.of(code),URI.create(callback),clock.instant());
  if(!tokens.scopes().containsAll(Set.of("login","inquiry")))throw KftcFailure.invalidResponse();
  var profile=account.profile(tokens.accessToken(),tokens.subject());
  if(!profile.subject().equals(tokens.subject().reveal()))throw KftcFailure.invalidResponse();
  String credential=encode(tokens);
  return new Grant(profile.subject(),credential,profile.accounts().stream().map(a->new RemoteAccount(a.reference().reveal(),a.bankCode(),a.bankName(),a.label(),a.mask(),a.transferAgreed()&&tokens.scopes().contains("transfer"))).toList());
 }
 public void unlink(String credential,String reference,String operation){
  ready();var access=usable(credential);if(transferScope(credential))unlink.unlink(access,SecretValue.of(reference),transactionId(),"transfer");var profile=account.profile(access,subject(credential));
  if(profile.accounts().stream().noneMatch(a->a.reference().reveal().equals(reference)))return;
  unlink.unlink(access,SecretValue.of(reference),transactionId());
 }
 public Grant refresh(String credential){
  ready();var profile=account.profile(usable(credential),subject(credential));
  return new Grant(profile.subject(),credential,profile.accounts().stream().map(a->new RemoteAccount(a.reference().reveal(),a.bankCode(),a.bankName(),a.label(),a.mask(),a.transferAgreed()&&transferScope(credential))).toList());
 }
 public KftcBalanceApi.Balance balance(String credential,String reference){
  queryReady();return balance.read(usable(credential),SecretValue.of(reference),transactionId(),requestedAt());
 }
 public KftcTransactionApi.Page transactions(String credential,String reference,LocalDate from,LocalDate to,String direction,String trace){
  queryReady();return transactions.read(usable(credential),new KftcTransactionApi.Search(SecretValue.of(reference),transactionId(),requestedAt(),
      KftcTransactionApi.Direction.valueOf(direction),from,null,to,null,KftcTransactionApi.Order.D,trace));
 }
 private void queryReady(){if(!queriesAvailable())throw new KftcFailure(KftcFailure.Reason.DISABLED);}
 String transactionId(){String alphabet="ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";var id=new StringBuilder(settings.transactionPrefix());for(int i=0;i<9;i++)id.append(alphabet.charAt(random.nextInt(alphabet.length())));return id.toString();}
 String requestedAt(){return DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withZone(ZoneId.of("Asia/Seoul")).format(clock.instant());}
 boolean transferScope(String credential){try{for(var scope:json.readTree(credential).path("scopes"))if("transfer".equals(scope.asText()))return true;return false;}catch(Exception ignored){return false;}}
 record TransferIdentity(SecretValue access,String name){@Override public String toString(){return "SandboxIdentity[REDACTED]";}}
 TransferIdentity transferIdentity(String credential,String source,String target){
  if(!settings.sandboxTransfersReady()||!transferScope(credential))throw Api.fault(422,"BANK_TRANSFER_CONSENT_REQUIRED","출금 동의가 필요해요. 계좌를 다시 연결해 주세요.","RECONNECT_ACCOUNT");
  var access=usable(credential);var profile=account.profile(access,subject(credential));
  if(profile.accounts().stream().noneMatch(a->a.reference().reveal().equals(source)&&a.transferAgreed())||profile.accounts().stream().noneMatch(a->a.reference().reveal().equals(target))||profile.customerName().isBlank())throw Api.fault(422,"BANK_TRANSFER_CONSENT_REQUIRED","계좌 등록 정보와 출금 동의를 다시 확인해 주세요.","RECONNECT_ACCOUNT");
  return new TransferIdentity(access,profile.customerName());
 }
 String encode(KftcTokenApi.Tokens tokens){
  try{return json.writeValueAsString(Map.of("v",1,"access",tokens.accessToken().reveal(),"refresh",tokens.refreshToken()==null?"":tokens.refreshToken().reveal(),
      "expires",tokens.expiresAt().getEpochSecond(),"scopes",tokens.scopes(),"subject",tokens.subject().reveal()));}catch(Exception ignored){throw KftcFailure.invalidResponse();}
 }
 SecretValue subject(String credential){try{String subject=KftcResponses.text(json.readTree(credential),"subject",10);KftcValues.pattern(subject,"[A-Za-z0-9]{10}");return SecretValue.of(subject);}catch(Exception ignored){throw KftcFailure.invalidResponse();}}
 SecretValue usable(String credential){
  try{var value=json.readTree(credential);if(value.path("v").asInt()!=1||!value.path("expires").isIntegralNumber()||!value.path("scopes").isArray())throw KftcFailure.invalidResponse();
   if(!Instant.ofEpochSecond(value.path("expires").asLong()).isAfter(clock.instant().plusSeconds(30)))throw Api.fault(422,"BANK_LINK_EXPIRED","계좌 인증 시간이 지났어요. 다시 연결해 주세요.","RECONNECT_ACCOUNT");
   boolean inquiry=false;for(var scope:value.path("scopes"))if(scope.isTextual()&&"inquiry".equals(scope.textValue()))inquiry=true;
   if(!inquiry)throw Api.fault(422,"BANK_LINK_EXPIRED","계좌 조회 동의를 다시 확인해 주세요.","RECONNECT_ACCOUNT");
   return SecretValue.of(KftcResponses.text(value,"access",32768));
  }catch(Api.Fault e){throw e;}catch(Exception ignored){throw KftcFailure.invalidResponse();}
 }
}
