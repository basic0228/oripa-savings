package local.oripa;

import java.util.*;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

/** Explicit owner-scoped provider refresh. No balance, transaction or transfer is requested. */
@Service
class BankLinkRefreshService {
 final BankLinkService links;
 BankLinkRefreshService(BankLinkService links){this.links=links;}
 Map<String,Object> refresh(UUID user,long version){
  links.ready();if(!links.gateway.refreshAvailable())throw UnconfiguredBankLinkGateway.unavailable();
  var snapshot=links.tx.execute(status->{
   links.lock(user);links.member(user,version);
   if(links.one("SELECT account_id FROM bank_link_account WHERE user_id=? AND status='REVOKING' LIMIT 1",user)!=null)throw fault(409,"BANK_LINK_UNLINK_PENDING","기존 계좌의 연결 해제를 먼저 완료해 주세요.","RETRY_UNLINK");
   var connection=connection(user);if(connection==null)throw fault(422,"BANK_LINK_EXPIRED","계좌 연결하기를 눌러 먼저 인증해 주세요.","RECONNECT_ACCOUNT");
   links.jdbc.update("UPDATE bank_link_profile SET generation=generation+1,updated_at=now() WHERE user_id=?",user);
   links.jdbc.update("UPDATE bank_link_intent SET status='CANCELLED',code_cipher=NULL,ticket_hash=NULL WHERE user_id=? AND status IN('WAITING','RETURNED')",user);
   connection.put("generation",links.jdbc.queryForMap("SELECT generation FROM bank_link_profile WHERE user_id=?",user).get("generation"));return connection;
  });
  BankLinkGateway.Grant grant;
  try{grant=links.gateway.refresh(links.secrets.decrypt(str(snapshot,"credential_cipher"),user,(UUID)snapshot.get("connection_id"),"credential"));links.validate(grant,true);}
  catch(Api.Fault f){throw f;}catch(RuntimeException ignored){throw fault(503,"BANK_LINK_REFRESH_FAILED","등록 정보를 확인하지 못했어요. 잠시 후 다시 확인해 주세요.","RETRY_REFRESH");}
  return links.tx.execute(status->{
   links.lock(user);links.member(user,version);var current=connection(user);
   Object generation=links.jdbc.queryForMap("SELECT generation FROM bank_link_profile WHERE user_id=?",user).get("generation");
   if(current==null||!Objects.equals(snapshot.get("connection_id"),current.get("connection_id"))||!Objects.equals(snapshot.get("credential_cipher"),current.get("credential_cipher"))||!Objects.equals(snapshot.get("generation"),generation))throw fault(409,"BANK_LINK_CHANGED","연결 정보가 바뀌었어요. 현재 계좌를 다시 확인해 주세요.","RELOAD_ACCOUNTS");
   // Import newly consented accounts for this identity, while keeping explicit unlinks effective.
   Set<String> blocked=new HashSet<>(links.jdbc.queryForList("SELECT ref_hash FROM bank_link_account WHERE connection_id=? AND user_id=? AND status IN('REVOKED','REVOKING')",String.class,current.get("connection_id"),user));
   var consentedAccounts=grant.accounts().stream().filter(a->!blocked.contains(links.secrets.fingerprint(a.reference()))).toList();
   links.save(user,new BankLinkGateway.Grant(grant.subject(),grant.credential(),consentedAccounts));return links.list(user);
  });
 }
 Map<String,Object> connection(UUID user){return links.one("SELECT connection_id,credential_cipher FROM bank_link_connection WHERE user_id=? AND provider=? AND environment=? AND status='ACTIVE'",user,links.gateway.provider(),links.gateway.environment());}
}
