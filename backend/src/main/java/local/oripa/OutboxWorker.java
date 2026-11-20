package local.oripa;

import java.util.*;
import java.security.SecureRandom;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import static local.oripa.Api.*;

@Component
class OutboxWorker {
  final Db db;final FinanceProvider provider;final LedgerService ledger;final SandboxBankService sandbox;final boolean enabled;final long pollMs,grantRetryMs;
  final SecureRandom random=new SecureRandom();
  OutboxWorker(Db db,FinanceProvider provider,LedgerService ledger,SandboxBankService sandbox,@Value("${oripa.worker-enabled}")boolean enabled,@Value("${oripa.poll-delay-ms}")long pollMs,@Value("${oripa.grant-retry-ms}")long grantRetryMs){this.db=db;this.provider=provider;this.ledger=ledger;this.sandbox=sandbox;this.enabled=enabled;this.pollMs=pollMs;this.grantRetryMs=grantRetryMs;}
  @Scheduled(fixedDelayString="${oripa.worker-delay-ms}") void tick(){
    if(!enabled)return;
    for(int i=0;i<8;i++){
      Map<String,Object> job=claim();if(job==null)return;
      try{run(job);}catch(Exception ex){
        // Never turn an infrastructure failure into a final transfer failure.
        retry(job,Math.max(pollMs,1000),"MOCK_WORKER_RETRY");
        System.err.println("MOCK worker retry: "+ex.getClass().getSimpleName());
      }
    }
  }
  Map<String,Object> claim(){return db.tx(()->{
    db.write("recoverLeases",Map.of());Map<String,Object> j=db.one("claim",Map.of());if(j==null)return null;
    UUID token=UUID.randomUUID();db.write("lease",obj("taskId",j.get("outbox_id"),"token",token));j.put("token",token);return j;
  });}
  Map<String,Object> jobParams(Map<String,Object> j){return obj("taskId",j.get("outbox_id"),"token",j.get("token"));}
  void done(Map<String,Object> j){db.write("done",jobParams(j));}
  void retry(Map<String,Object> j,long delay,String error){db.tx(()->{Map<String,Object> p=jobParams(j);p.put("delay",delay);p.put("error",error);db.write("retry",p);return null;});}
  void run(Map<String,Object> j){
    UUID oid=id(j,"opening_id");String type=str(j,"task_type");
    if(type.equals("GRANT")){grant(j);return;}
    Map<String,Object> o=db.tx(()->{
      Map<String,Object> row=db.one("lockOpening",obj("id",oid));Map<String,Object> t=db.one("lockTransfer",obj("id",oid));
      if(Set.of("SUCCEEDED","FAILED","REVERSED").contains(str(t,"status"))){done(j);return null;}
      if("CREATED".equals(row.get("status"))){states(oid,"REQUESTED","REQUESTED",null,null,null);row.put("status","REQUESTED");}
      return row;
    });
    if(o==null)return;
    String key=str(o,"idempotency_key");
    // Every restart/retry looks up the fixed provider key before considering submit.
    boolean bankTest=key.startsWith("mock:sandbox:");
    if(key.startsWith("mock:qa:")&&!(provider instanceof MockFinanceProvider))
      throw new IllegalStateException("Synthetic fixture requires the local mock provider");
    FinanceProvider.Result result=bankTest?sandbox.execute(oid):provider.lookupTransfer(key);
    if(result==null&&!bankTest){
      if(!type.equals("SUBMIT")||Set.of("UNKNOWN").contains(str(o,"status"))){retry(j,pollMs,"ACCEPTANCE_UNKNOWN");return;}
      Map<String,Object> t=db.one("transfer",obj("id",oid));
      Map<String,Object> s=db.one("account",obj("account",o.get("source_account_id"),"user",o.get("user_id"))),target=db.one("account",obj("account",o.get("target_account_id"),"user",o.get("user_id")));
      result=provider.submitTransfer(new FinanceProvider.TransferInput(id(t,"transfer_id"),key,str(s,"provider_account_ref"),str(target,"provider_account_ref"),((Number)o.get("amount_krw")).longValue(),str(o,"mock_scenario")));
    }
    apply(oid,result);
    Map<String,Object> t=db.one("transfer",obj("id",oid));
    if(type.equals("SUBMIT"))db.tx(()->{done(j);if(!Set.of("SUCCEEDED","FAILED","REVERSED").contains(str(t,"status")))ledger.task(oid,id(t,"transfer_id"),"STATUS_QUERY",pollMs);return null;});
    else if(Set.of("SUCCEEDED","FAILED","REVERSED").contains(str(t,"status")))db.tx(()->{done(j);return null;});
    else retry(j,Math.min(300000,pollMs*(1L+((Number)j.get("attempt_count")).longValue())),null);
  }
  void states(UUID oid,String os,String ts,String receipt,String failure,String ref){
    db.write("transferState",obj("id",oid,"status",ts,"failure",failure,"ref",ref));
    db.write("openingState",obj("id",oid,"status",os,"receipt",receipt));
  }
  void apply(UUID oid,FinanceProvider.Result r){db.tx(()->{
    Map<String,Object> o=db.one("lockOpening",obj("id",oid)),t=db.one("lockTransfer",obj("id",oid));
    String old=str(t,"status"),next=r.normalizedStatus();UUID tid=id(t,"transfer_id");
    int inserted=db.write("event",obj("eventId",UUID.randomUUID(),"transferId",tid,"dedup",r.eventDedupKey(),"status",next,"failure",r.failureCode()));
    if(inserted==0)return null;
    if(old.equals(next))return null;
    if(!Models.allows(old,next)){
      if(Set.of("SUCCEEDED","FAILED","REVERSED").contains(next))openCase(oid,tid,"EVENT_CONFLICT","CONTRADICTORY_FINAL_EVENT");
      return null; // Delayed PROCESSING cannot regress an UNKNOWN/final outcome.
    }
    if(next.equals("SUCCEEDED")&&r.receiptConfirmedAt()==null){openCase(oid,tid,"EVENT_CONFLICT","MISSING_RECEIPT_EVIDENCE");return null;}
    String os=switch(next){case "SUCCEEDED"->"TRANSFER_SUCCEEDED";case "UNKNOWN","DEBIT_ONLY"->"UNKNOWN";case "REVERSED"->"REVERSED";default->next;};
    states(oid,os,next,r.receiptConfirmedAt(),r.failureCode(),r.providerTransferRef());
    if(next.equals("SUCCEEDED")){
      if(str(o,"idempotency_key").startsWith("mock:qa:"))db.write("recordQaReceipt",obj("id",oid,"receipt",r.receiptConfirmedAt()));
      db.write("resolveCases",obj("id",oid));ledger.task(oid,tid,"GRANT",0);}
    if(next.equals("REVERSED")){db.write("revoke",obj("id",oid));db.write("resolveCases",obj("id",oid));}
    if(next.equals("FAILED"))db.write("resolveCases",obj("id",oid));
    if(next.equals("DEBIT_ONLY"))openCase(oid,tid,"DEBIT_ONLY","WAIT_FOR_RECEIPT_OR_RETURN");
    return null;
  });}
  void openCase(UUID oid,UUID tid,String type,String details){db.write("case",obj("caseId",UUID.randomUUID(),"id",oid,"transferId",tid,"caseType",type,"details",details));}
  void grant(Map<String,Object> j){
    UUID oid=id(j,"opening_id");
    boolean ready=db.tx(()->{
      Map<String,Object> o=db.one("lockOpening",obj("id",oid)),t=db.one("lockTransfer",obj("id",oid));
      if(!"TRANSFER_SUCCEEDED".equals(o.get("status"))||!"SUCCEEDED".equals(t.get("status"))){done(j);return false;}
      if(str(o,"idempotency_key").startsWith("mock:qa:")&&db.number("countQaReceipt",obj("id",oid))!=1)throw new IllegalStateException("Synthetic dual-leg receipt required");
      if(str(o,"idempotency_key").startsWith("mock:sandbox:")&&!sandbox.confirmed(oid))throw new IllegalStateException("Sandbox receipt required");
      if(ledger.applicationRarity!=null&&ledger.applicationRarity.opening(oid)!=null)ledger.applicationRarity.requireEnabled();
      if(db.one("draw",obj("id",oid))==null){
        if(ledger.applicationRarity!=null&&ledger.applicationRarity.draw(o,random))return true;
        List<Map<String,Object>> pool=ledger.pool(id(o,"pack_version_id"),(UUID)o.get("catalog_pack_id"));
        if(pool.isEmpty()){openCase(oid,id(t,"transfer_id"),"MISSING_GRANT","POOL_UNAVAILABLE");throw new IllegalStateException("pool unavailable");}
        Map<String,Object> card=CollectionProbability.choose(pool,random);
        db.write("drawInsert",obj("drawId",UUID.randomUUID(),"id",oid,"user",o.get("user_id"),"version",o.get("pack_version_id"),"card",card.get("id"),"asset",card.get("asset_id_snapshot"),"algorithm",card.get("original_render")!=null?"secure-random-original-v1":card.get("policy_id")==null?"secure-random-weighted-v1":"secure-random-group-v1"));
      }
      return true;
    });
    if(!ready)return;
    boolean pause=db.tx(()->{
      Map<String,Object> o=db.one("lockOpening",obj("id",oid));
      if("GRANT_WRITE_FAILURE".equals(o.get("mock_scenario"))&&!Boolean.TRUE.equals(o.get("mock_grant_failure_consumed"))){db.write("consumeGrantFailure",obj("id",oid));openCase(oid,id(j,"transfer_id"),"MISSING_GRANT","FIXTURE_GRANT_WRITE_FAILURE");return true;}
      return false;
    });
    if(pause){retry(j,grantRetryMs,"FIXTURE_GRANT_WRITE_FAILURE");return;}
    db.tx(()->{
      Map<String,Object> o=db.one("lockOpening",obj("id",oid)),t=db.one("lockTransfer",obj("id",oid));
      if("TRANSFER_SUCCEEDED".equals(o.get("status"))&&"SUCCEEDED".equals(t.get("status"))){
        db.write("grantInsert",obj("grantId",UUID.randomUUID(),"id",oid));
        db.write("openingState",obj("id",oid,"status","GRANTED"));db.write("resolveCases",obj("id",oid));
      }
      done(j);return null;
    });
  }
  void fixture(UUID oid,String code){
    ledger.view(oid);Map<String,Object> t=db.one("transfer",obj("id",oid));
    if(str(t,"provider_idempotency_key").startsWith("mock:sandbox:"))throw fault(422,"BANK_SANDBOX_EVENT_NOT_ALLOWED","은행 이체 테스트 결과는 금융결제원 응답으로 확인해요.","POLL_STATUS");
    FinanceProvider.Result result=provider.normalizeEvent(str(t,"provider_idempotency_key"),code);apply(oid,result);
  }
}
