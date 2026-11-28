package local.oripa;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import com.fasterxml.jackson.databind.ObjectMapper;
import local.oripa.kftc.common.KftcFailure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

/** Explicit member-scoped reads. No balance/history is persisted or sent to the reward ledger. */
@Service
class BankLinkInquiryService {
 private static final Logger LOG=LoggerFactory.getLogger(BankLinkInquiryService.class);
 private enum Inquiry { BALANCE, TRANSACTIONS }
 private final JdbcTemplate jdbc;private final BankLinkGateway gateway;private final BankLinkSecrets secrets;private final ObjectMapper json;
 private final Set<UUID> inFlight=ConcurrentHashMap.newKeySet();
 private static final ZoneId KST=ZoneId.of("Asia/Seoul");
 BankLinkInquiryService(JdbcTemplate jdbc,BankLinkGateway gateway,BankLinkSecrets secrets,ObjectMapper json){this.jdbc=jdbc;this.gateway=gateway;this.secrets=secrets;this.json=json;}
 record Snapshot(UUID user,UUID account,UUID connection,long generation,long version,String credentialCipher,String referenceCipher){
  @Override public String toString(){return "AccountInquirySnapshot[REDACTED]";}
 }
 void available(){if(!gateway.available()||!gateway.queriesAvailable())throw fault(503,"BANK_LINK_QUERY_UNAVAILABLE","계좌 조회 기능을 준비하고 있어요.","NONE");}
 Snapshot snapshot(UUID user,long version,UUID account){
  var rows=jdbc.queryForList("SELECT a.connection_id,a.ref_cipher,c.credential_cipher,p.generation FROM bank_link_account a JOIN bank_link_connection c USING(connection_id,user_id) JOIN bank_link_profile p USING(user_id) JOIN app_user u USING(user_id) WHERE a.user_id=? AND a.account_id=? AND a.status='ACTIVE' AND c.status='ACTIVE' AND c.provider=? AND c.environment=? AND u.status='ACTIVE' AND u.credential_version=?",user,account,gateway.provider(),gateway.environment(),version);
  if(rows.isEmpty())throw fault(404,"RESOURCE_NOT_FOUND","조회할 수 있는 연결 계좌를 찾을 수 없어요.","BACK_TO_LIST");
  var row=rows.get(0);return new Snapshot(user,account,(UUID)row.get("connection_id"),((Number)row.get("generation")).longValue(),version,(String)row.get("credential_cipher"),(String)row.get("ref_cipher"));
 }
 void unchanged(Snapshot before){
  Snapshot now;try{now=snapshot(before.user(),before.version(),before.account());}catch(Fault e){throw changed();}
  if(!now.equals(before))throw changed();
 }
 Fault changed(){return fault(409,"BANK_LINK_CHANGED","조회 중 계좌 연결 정보가 바뀌었어요. 다시 확인해 주세요.","REFRESH_ACCOUNTS");}
 void begin(UUID user){available();if(!inFlight.add(user))throw fault(429,"BANK_LINK_QUERY_BUSY","진행 중인 계좌 조회가 끝난 뒤 다시 확인해 주세요.","WAIT");}
 void end(UUID user){inFlight.remove(user);}
 Map<String,Object> registration(UUID user,long version,UUID account){
  if(!gateway.registrationAvailable())throw unavailable();begin(user);try{var s=snapshot(user,version,account);var r=gateway.registration(credential(s),reference(s));unchanged(s);return obj("accountId",account,"bankName",r.bankName(),"mask",r.mask(),"holderMasked",r.holderMasked(),"accountType",r.accountType(),"active",r.active(),"inquiryAgreed",r.inquiryAgreed(),"transferAgreed",r.transferAgreed(),"inquiryAgreedAt",r.inquiryAgreedAt(),"transferAgreedAt",r.transferAgreedAt(),"checkedAt",Instant.now().toString());}catch(Fault e){throw e;}catch(RuntimeException ignored){throw unavailable();}finally{end(user);}
 }
 String credential(Snapshot s){return secrets.decrypt(s.credentialCipher(),s.user(),s.connection(),"credential");}
 String reference(Snapshot s){return secrets.decrypt(s.referenceCipher(),s.user(),s.account(),"account-reference");}
 Map<String,Object> balance(UUID user,long version,UUID account){
  begin(user);try{var s=snapshot(user,version,account);var result=gateway.balance(credential(s),reference(s));unchanged(s);
   return obj("accountId",account,"balanceKrw",result.balanceKrw(),"availableKrw",result.availableKrw(),"bankName",result.bankName(),"productName",result.productName(),"accountType",result.accountType(),"checkedAt",Instant.now().toString());
  }catch(Fault e){throw e;}catch(RuntimeException e){throw queryFailed(Inquiry.BALANCE,e);}finally{end(user);}
 }
 Map<String,Object> transactions(UUID user,long version,UUID account,LocalDate from,LocalDate to,String direction,String cursor){
  available();if(from==null||to==null||from.isAfter(to)||to.isAfter(LocalDate.now(KST))||ChronoUnit.DAYS.between(from,to)>92||!Set.of("A","I","O").contains(direction))throw fault(400,"INVALID_REQUEST","조회 기간은 최대 93일로 선택해 주세요.","CHANGE_PERIOD");
  begin(user);try{var s=snapshot(user,version,account);String trace=cursor==null?null:trace(cursor,s,from,to,direction);
   var result=gateway.transactions(credential(s),reference(s),from,to,direction,trace);unchanged(s);
   String next=result.hasNext()?cursor(result.nextTrace(),s,from,to,direction):null;
   var items=result.entries().stream().map(e->obj("date",e.date().toString(),"time",e.time().toString(),"direction",e.direction(),"type",e.type(),"description",e.description(),"amountKrw",e.amountKrw(),"balanceAfterKrw",e.balanceAfterKrw())).toList();
   return obj("accountId",account,"items",items,"nextCursor",next,"checkedAt",Instant.now().toString());
  }catch(Fault e){throw e;}catch(RuntimeException e){throw queryFailed(Inquiry.TRANSACTIONS,e);}finally{end(user);}
 }
 private Fault queryFailed(Inquiry inquiry,RuntimeException failure){
  // Never log the throwable, upstream payload, request parameters, or account/member identifiers.
  if(failure instanceof KftcFailure kftc){
   LOG.warn("Bank inquiry failed: operation={} reason={} providerCode={} bankCode={}",inquiry,kftc.reason(),kftc.providerCode(),kftc.bankCode());
  }else{
   LOG.warn("Bank inquiry failed: operation={} reason=INTERNAL",inquiry);
  }
  return unavailable();
 }
 Fault unavailable(){return fault(503,"BANK_LINK_QUERY_FAILED","계좌 정보를 조회하지 못했어요. 잠시 후 다시 확인해 주세요.","RETRY_QUERY");}
 String cursor(String trace,Snapshot s,LocalDate from,LocalDate to,String direction){
  if(trace==null||!trace.matches("[A-Za-z0-9]{1,20}"))throw unavailable();
  try{return secrets.encrypt(json.writeValueAsString(Map.of("v",1,"trace",trace,"from",from.toString(),"to",to.toString(),"direction",direction,"generation",s.generation(),"expires",Instant.now().plusSeconds(300).getEpochSecond())),s.user(),s.account(),"transactions-cursor");}
  catch(RuntimeException e){throw e;}catch(Exception ignored){throw unavailable();}
 }
 String trace(String cursor,Snapshot s,LocalDate from,LocalDate to,String direction){
  try{if(cursor.length()>4096)throw new IllegalArgumentException();var data=json.readTree(secrets.decrypt(cursor,s.user(),s.account(),"transactions-cursor"));
   if(data.path("v").asInt()!=1||!data.path("generation").isIntegralNumber()||data.path("generation").asLong()!=s.generation()||!data.path("expires").isIntegralNumber()||data.path("expires").asLong()<=Instant.now().getEpochSecond()
       ||!from.toString().equals(data.path("from").asText())||!to.toString().equals(data.path("to").asText())||!direction.equals(data.path("direction").asText())||!data.path("trace").asText().matches("[A-Za-z0-9]{1,20}"))throw new IllegalArgumentException();
   return data.path("trace").asText();
  }catch(Exception ignored){throw fault(409,"BANK_LINK_CURSOR_EXPIRED","조회 조건이 바뀌었거나 조회 시간이 지났어요. 처음부터 다시 조회해 주세요.","RESTART_QUERY");}
 }
}
