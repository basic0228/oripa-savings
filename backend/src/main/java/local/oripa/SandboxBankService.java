package local.oripa;

import java.time.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import local.oripa.kftc.common.*;
import local.oripa.kftc.config.KftcSettings;
import local.oripa.kftc.http.*;
import local.oripa.kftc.token.KftcTokenApi;
import local.oripa.kftc.withdraw.KftcWithdrawalApi;
import local.oripa.kftc.deposit.KftcDepositApi;
import local.oripa.kftc.receive.KftcRecipientApi;
import local.oripa.kftc.transfer.TransferFields.*;
import static local.oripa.Api.*;

/** Executes a two-leg KFTC simulator transfer. The ledger, totals and rewards remain MOCK. */
@Service
class SandboxBankService {
 final BankLinkService links;final LedgerService ledger;final KftcSettings settings;
 final KftcTokenApi tokens;final KftcWithdrawalApi withdrawals;final KftcDepositApi deposits;final KftcTransport transport;
 final KftcRecipientApi recipients;final BankLinkInquiryService inquiries;
 SandboxBankService(BankLinkService links,LedgerService ledger,KftcSettings settings,KftcTokenApi tokens,KftcWithdrawalApi withdrawals,KftcDepositApi deposits,KftcTransport transport,KftcRecipientApi recipients,BankLinkInquiryService inquiries){this.links=links;this.ledger=ledger;this.settings=settings;this.tokens=tokens;this.withdrawals=withdrawals;this.deposits=deposits;this.transport=transport;this.recipients=recipients;this.inquiries=inquiries;}
 KftcBankLinkGateway gateway(){if(!(links.gateway instanceof KftcBankLinkGateway g)||!"SANDBOX".equals(g.environment()))throw unavailable();return g;}
 Fault unavailable(){return fault(503,"BANK_SANDBOX_NOT_CONFIGURED","은행 이체 테스트 설정을 준비하고 있어요. 체험 계좌로 모의저축은 계속 이용할 수 있어요.","USE_MOCK_ACCOUNTS");}
 void ready(){if(!settings.sandboxTransfersReady())throw unavailable();gateway();}
 Map<String,Object> state(UUID user){var linked=links.list(user);return obj("available",settings.sandboxTransfersReady()&&links.gateway instanceof KftcBankLinkGateway&&"SANDBOX".equals(links.gateway.environment()),"environment","SANDBOX","realMoneyMoved",false,"recipientAvailable",settings.recipientChecksEnabled(),"consentEnabled",settings.sandboxTransfersEnabled(),"setupRequired",!settings.sandboxTransfersReady(),"accounts",linked.get("accounts"));}
 Map<String,Object> account(UUID user,UUID id){var a=links.one("SELECT a.*,c.credential_cipher,c.status AS connection_status FROM bank_link_account a JOIN bank_link_connection c USING(connection_id,user_id) WHERE a.account_id=? AND a.user_id=?",id,user);if(a==null)throw links.missing();if(!"ACTIVE".equals(a.get("status"))||!"ACTIVE".equals(a.get("connection_status"))||a.get("account_mask_positioned")==null)throw fault(422,"BANK_LINK_EXPIRED","계좌 등록 정보를 새로고침하거나 다시 연결해 주세요.","RECONNECT_ACCOUNT");return a;}
 record Pair(Map<String,Object> source,Map<String,Object> target){}
 Pair pair(UUID user,long version,Models.Create request){ready();links.member(user,version);if(request.sourceAccountId().equals(request.targetAccountId()))throw fault(422,"BANK_SANDBOX_SAME_ACCOUNT","보낼 계좌와 받을 계좌를 다르게 골라 주세요.","CHANGE_ACCOUNT");var s=account(user,request.sourceAccountId());var t=account(user,request.targetAccountId());String credential=links.secrets.decrypt(str(s,"credential_cipher"),user,id(s,"connection_id"),"credential");if(!Objects.equals(s.get("connection_id"),t.get("connection_id"))||!Boolean.TRUE.equals(s.get("transfer_agreed"))||!gateway().transferScope(credential))throw fault(422,"BANK_TRANSFER_CONSENT_REQUIRED","출금 동의가 필요해요. 계좌 연결하기에서 출금에 동의한 뒤 다시 확인해 주세요.","RECONNECT_ACCOUNT");return new Pair(s,t);}
 Map<String,Object> preview(UUID user,long version,Models.Create request){return ledger.db.tx(()->{var p=ledger.validPack(request.packId(),request.packVersionId());String reason=null,code=null;try{pair(user,version,request);}catch(Fault f){reason=f.getMessage();code=f.code;}var quota=ledger.rewardQuota.inspect(user);if(reason==null&&!quota.available()){reason=DailyRewardQuota.MESSAGE;code=DailyRewardQuota.CODE;}return obj("allowed",reason==null,"reason",reason,"reasonCode",code,"dailyRewardQuota",quota.view(),"amountKrw",p.get("amount_krw"),"environment","SANDBOX","realMoneyMoved",false);});}
 LedgerService.Created create(UUID user,long version,Models.Create request){return ledger.db.tx(()->{
  ledger.db.one("lockUser",obj("user",user));links.lock(user);links.member(user,version);
  var replay=ledger.db.one("replay",obj("user",user,"key",request.clientRequestId()));
  if(replay!=null){if(!Arrays.equals((byte[])replay.get("request_payload_hash"),request.hash())||row(id(replay,"opening_id"))==null)throw fault(409,"IDEMPOTENCY_CONFLICT","같은 요청 번호에 다른 내용이 있어요. 이전 결과를 확인해 주세요.","USE_ORIGINAL_REQUEST");return new LedgerService.Created(id(replay,"opening_id"),false);}
  var pair=pair(user,version,request);var internal=ledger.db.list("accounts",obj("user",user));
  UUID source=internal.stream().filter(a->"WITHDRAWAL".equals(a.get("account_role"))).map(a->id(a,"account_id")).findFirst().orElseThrow(this::unavailable);
  UUID target=internal.stream().filter(a->"SAVINGS".equals(a.get("account_role"))).map(a->id(a,"account_id")).findFirst().orElseThrow(this::unavailable);
  var created=ledger.create(request,new LedgerService.SandboxAccounts(source,target,display(pair.source()),display(pair.target())));
  long generation=((Number)links.jdbc.queryForMap("SELECT generation FROM bank_link_profile WHERE user_id=?",user).get("generation")).longValue();
  links.jdbc.update("INSERT INTO sandbox_bank_transfer(opening_id,user_id,source_bank_id,target_bank_id,connection_id,credential_version,profile_generation,credential_fingerprint,withdrawal_id,deposit_id,recipient_check_required,recipient_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",created.id(),user,request.sourceAccountId(),request.targetAccountId(),pair.source().get("connection_id"),version,generation,links.secrets.fingerprint(str(pair.source(),"credential_cipher")),gateway().transactionId(),gateway().transactionId(),settings.recipientChecksEnabled(),settings.recipientChecksEnabled()?gateway().transactionId():null);return created;
 });}
 String display(Map<String,Object> a){return str(a,"bank_name")+" · "+str(a,"account_mask_positioned");}
 Map<String,Object> recipient(UUID user,long version,Models.Create request){
  if(!settings.recipientChecksEnabled())throw unavailable();var pair=pair(user,version,request);var pack=ledger.validPack(request.packId(),request.packVersionId());long amount=((Number)pack.get("amount_krw")).longValue();
  inquiries.begin(user);var stage=RecipientCheckFailure.Stage.ACCOUNT_INFORMATION;try{var s=inquiries.snapshot(user,version,request.sourceAccountId());var t=inquiries.snapshot(user,version,request.targetAccountId());var identity=gateway().transferIdentity(inquiries.credential(s),inquiries.reference(s),inquiries.reference(t));
   stage=RecipientCheckFailure.Stage.INSTITUTION_AUTH;var institution=tokens.institution();stage=RecipientCheckFailure.Stage.RECIPIENT_QUERY;
   var result=recipients.read(institution,new KftcRecipientApi.Request(new ContractAccount("N",settings.sandboxContract()),gateway().transactionId(),SecretValue.of(inquiries.reference(t)),str(pair.target(),"bank_code"),Long.toString(amount),gateway().requestedAt(),customer(user,identity.name(),inquiries.reference(s))));
   inquiries.unchanged(s);inquiries.unchanged(t);return obj("targetAccountId",request.targetAccountId(),"bankName",result.bankName(),"mask",result.mask(),"holderMasked",result.holderMasked(),"amountKrw",amount,"receivable",true,"checkedAt",Instant.now().toString(),"environment","SANDBOX","realMoneyMoved",false);
  }catch(Api.Fault f){throw f;}catch(RuntimeException failure){throw RecipientCheckFailure.map(stage,failure);}finally{inquiries.end(user);}
 }
 Customer customer(UUID user,String name,String reference){return new Customer(name,user.toString().replace("-","").substring(0,20),"TR",SecretValue.of(reference));}
 Map<String,Object> row(UUID opening){return links.one("SELECT * FROM sandbox_bank_transfer WHERE opening_id=?",opening);}
 boolean confirmed(UUID opening){var r=row(opening);return r!=null&&(!Boolean.TRUE.equals(r.get("recipient_check_required"))||Boolean.TRUE.equals(r.get("recipient_checked")))&&!Boolean.TRUE.equals(r.get("stopped"))&&"SUCCEEDED".equals(r.get("withdrawal_status"))&&"SUCCEEDED".equals(r.get("deposit_status"));}
 record Context(String credential,String source,String target){@Override public String toString(){return "SandboxContext[REDACTED]";}}
 Context context(Map<String,Object> r){return links.tx.execute(tx->{
  UUID user=id(r,"user_id");links.lock(user);links.member(user,((Number)r.get("credential_version")).longValue());
  var current=row(id(r,"opening_id"));if(current==null||Boolean.TRUE.equals(current.get("stopped")))throw fault(409,"BANK_SANDBOX_STOPPED","이체 테스트를 중단했어요.","BACK_TO_PACK");
  var s=account(user,id(r,"source_bank_id"));var t=account(user,id(r,"target_bank_id"));
  var profile=links.jdbc.queryForMap("SELECT generation FROM bank_link_profile WHERE user_id=?",user);
  if(!Objects.equals(r.get("connection_id"),s.get("connection_id"))||!Objects.equals(r.get("connection_id"),t.get("connection_id"))||!Objects.equals(r.get("profile_generation"),profile.get("generation"))||!Objects.equals(r.get("credential_fingerprint"),links.secrets.fingerprint(str(s,"credential_cipher")))||!Boolean.TRUE.equals(s.get("transfer_agreed")))throw fault(409,"BANK_LINK_CHANGED","계좌 연결 정보가 바뀌었어요. 다시 확인해 주세요.","RECONNECT_ACCOUNT");
  return new Context(links.secrets.decrypt(str(s,"credential_cipher"),user,id(r,"connection_id"),"credential"),links.secrets.decrypt(str(s,"ref_cipher"),user,id(s,"account_id"),"account-reference"),links.secrets.decrypt(str(t,"ref_cipher"),user,id(t,"account_id"),"account-reference"));
 });}
 FinanceProvider.Result result(UUID opening,String status,String failure){return new FinanceProvider.Result("sandbox:"+opening,status,"SUCCEEDED".equals(status)?Instant.now().toString():null,"sandbox:"+opening+":"+status,failure);}
 FinanceProvider.Result execute(UUID opening){
  var r=row(opening);if(r==null)throw new IllegalStateException("Sandbox transfer metadata required");
  if(Boolean.TRUE.equals(r.get("stopped")))return result(opening,"FAILED","BANK_SANDBOX_STOPPED");
  try{
   ready();Context ctx=context(r);var institution=tokens.institution();
   long amount=((Number)links.jdbc.queryForMap("SELECT amount_krw FROM opening WHERE opening_id=?",opening).get("amount_krw")).longValue();
   if(Boolean.TRUE.equals(r.get("recipient_check_required"))&&!Boolean.TRUE.equals(r.get("recipient_checked"))){
    var identity=gateway().transferIdentity(ctx.credential(),ctx.source(),ctx.target());var target=account(id(r,"user_id"),id(r,"target_bank_id"));
    try{recipients.read(institution,new KftcRecipientApi.Request(new ContractAccount("N",settings.sandboxContract()),str(r,"recipient_id"),SecretValue.of(ctx.target()),str(target,"bank_code"),Long.toString(amount),gateway().requestedAt(),customer(id(r,"user_id"),identity.name(),ctx.source())));context(r);links.jdbc.update("UPDATE sandbox_bank_transfer SET recipient_checked=true,updated_at=now() WHERE opening_id=? AND stopped=false",opening);}catch(RuntimeException ignored){return result(opening,"FAILED","BANK_SANDBOX_RECIPIENT_FAILED");}
   }
   for(String leg:List.of("withdrawal","deposit")){
    r=row(opening);String status=str(r,leg+"_status");if("FAILED".equals(status))return result(opening,"FAILED","BANK_SANDBOX_"+leg.toUpperCase()+"_FAILED");if("SUCCEEDED".equals(status))continue;
    ctx=context(r);
    if("NEW".equals(status)){
     var identity=gateway().transferIdentity(ctx.credential(),ctx.source(),ctx.target());String at=gateway().requestedAt();
     var claimRow=r;int claimed=links.tx.execute(tx->{context(claimRow);return links.jdbc.update("UPDATE sandbox_bank_transfer SET "+leg+"_status='STARTED',"+leg+"_day=?,updated_at=now() WHERE opening_id=? AND "+leg+"_status='NEW' AND stopped=false",at.substring(0,8),opening);});
     if(claimed!=1)return result(opening,"UNKNOWN","BANK_SANDBOX_RESULT_PENDING");
     var customer=new Customer(identity.name(),id(r,"user_id").toString().replace("-","").substring(0,20),"TR",SecretValue.of(ctx.source()));
     try{
      JsonNode body;
      if(leg.equals("withdrawal")){
       var req=new KftcWithdrawalApi.Withdrawal(new ContractAccount("N",settings.sandboxContract()),"ORIPA TEST",str(r,"withdrawal_id"),SecretValue.of(ctx.source()),Long.toString(amount),at,customer);
       body=withdrawals.execute(identity.access(),req);status=wireStatus(body,false);
       if("SUCCEEDED".equals(status))withdrawals.decode(body,req);
      }else{
       var req=new KftcDepositApi.Deposit(new ContractAccount("N",settings.sandboxContract()),SecretValue.of("NONE"),"ORIPA TEST",true,str(r,"deposit_id"),SecretValue.of(ctx.target()),"ORIPA TEST",Long.toString(amount),at,customer,str(r,"withdrawal_id"),Boolean.TRUE.equals(r.get("recipient_checked"))?str(r,"recipient_id"):null);
       body=deposits.execute(institution,req);status=wireStatus(body,true);
       if("SUCCEEDED".equals(status))deposits.decode(body,req);
      }
     }catch(RuntimeException ignored){status="UNKNOWN";}
    }else{
     try{status=lookup(institution,r,leg,amount,ctx);}catch(RuntimeException ignored){status="UNKNOWN";}
    }
    links.jdbc.update("UPDATE sandbox_bank_transfer SET "+leg+"_status=?,updated_at=now() WHERE opening_id=? AND "+leg+"_status NOT IN('SUCCEEDED','FAILED') AND stopped=false",status,opening);
    status=str(row(opening),leg+"_status");
    if("UNKNOWN".equals(status))return result(opening,"UNKNOWN","BANK_SANDBOX_RESULT_PENDING");
    if("FAILED".equals(status))return result(opening,"FAILED","BANK_SANDBOX_"+leg.toUpperCase()+"_FAILED");
   }
   context(row(opening));return result(opening,"SUCCEEDED",null);
  }catch(Api.Fault ignored){return result(opening,"FAILED","BANK_SANDBOX_CONNECTION_CHANGED");}
   catch(RuntimeException ignored){return result(opening,"UNKNOWN","BANK_SANDBOX_RESULT_PENDING");}
 }
 static String wireStatus(JsonNode body,boolean deposit){
  String code=KftcResponses.text(body,"rsp_code",5);if(!"A0000".equals(code))return Set.of("A0007","A0009").contains(code)?"UNKNOWN":"FAILED";
  JsonNode item=body;if(deposit){if(!"1".equals(body.path("res_cnt").asText())||!body.path("res_list").isArray()||body.path("res_list").size()!=1)throw KftcFailure.invalidResponse();item=body.path("res_list").get(0);}
  String bank=KftcResponses.text(item,"bank_rsp_code",3);return "000".equals(bank)?"SUCCEEDED":Set.of("400","803","804","822").contains(bank)?"UNKNOWN":"FAILED";
 }
 String lookup(SecretValue institution,Map<String,Object> r,String leg,long amount,Context ctx){
  String transaction=str(r,leg+"_id"),day=str(r,leg+"_day");KftcValues.pattern(day,"[0-9]{8}");
  var request=Map.<String,Object>of("check_type",leg.equals("withdrawal")?"1":"2","tran_dtime",gateway().requestedAt(),"req_cnt","1","req_list",List.of(Map.of("tran_no","1","org_bank_tran_id",transaction,"org_bank_tran_date",day,"org_tran_amt",Long.toString(amount))));
  JsonNode body=transport.send(KftcRequest.json(KftcOperation.TRANSFER_RESULT,request,institution));
  if(!"A0000".equals(KftcResponses.text(body,"rsp_code",5)))return "UNKNOWN";
  if(body.has("res_list")==body.has("req_list"))throw KftcFailure.invalidResponse();
  String count=body.has("res_cnt")?body.path("res_cnt").asText():body.path("req_cnt").asText();if(!"1".equals(count))throw KftcFailure.invalidResponse();
  JsonNode rows=body.has("res_list")?body.path("res_list"):body.path("req_list");if(!rows.isArray()||rows.size()!=1)throw KftcFailure.invalidResponse();var item=rows.get(0);
  KftcResponses.matches(item,"tran_no","1");KftcResponses.matches(item,"bank_tran_id",transaction);KftcResponses.matches(item,"bank_tran_date",day);
  String referenceField=leg.equals("withdrawal")?"wd_fintech_use_num":"dps_fintech_use_num";if(item.hasNonNull(referenceField))KftcResponses.matches(item,referenceField,leg.equals("withdrawal")?ctx.source():ctx.target());
  if(KftcResponses.amount(item,"tran_amt")!=amount)throw KftcFailure.invalidResponse();String code=KftcResponses.text(item,"bank_rsp_code",3);
  return "000".equals(code)?"SUCCEEDED":Set.of("400","803","804","822").contains(code)?"UNKNOWN":"FAILED";
 }
 void stop(UUID user,UUID opening){links.tx.execute(tx->{links.lock(user);var o=links.one("SELECT status FROM opening WHERE opening_id=? AND user_id=? FOR UPDATE",opening,user);var r=row(opening);if(o==null||r==null||!user.equals(r.get("user_id")))throw links.missing();if(!"UNKNOWN".equals(o.get("status")))throw fault(409,"BANK_SANDBOX_NOT_PENDING","현재 테스트 결과를 다시 확인해 주세요.","POLL_STATUS");links.jdbc.update("UPDATE sandbox_bank_transfer SET stopped=true,updated_at=now() WHERE opening_id=? AND user_id=?",opening,user);ledger.db.write("transferState",obj("id",opening,"status","FAILED","failure","BANK_SANDBOX_STOPPED","ref",null));ledger.db.write("openingState",obj("id",opening,"status","FAILED","receipt",null));ledger.db.write("resolveCases",obj("id",opening));return null;});}
}
