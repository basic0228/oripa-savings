package local.oripa;

import java.util.*;
import org.springframework.stereotype.Component;
import static local.oripa.Api.*;

/** Durable in-process simulator; acceptance commits independently of the worker. */
@Component
class MockFinanceProvider implements FinanceProvider {
  final Db db;
  MockFinanceProvider(Db db){this.db=db;}
  public Verification verifyAccount(Map<String,Object> a){return new Verification(Boolean.TRUE.equals(a.get("owner_verified")),str(a,"account_type"),str(a,"deposit_capability"),null,"MOCK_FIXTURE_ONLY");}
  public Result submitTransfer(TransferInput in){
    if(!in.providerIdempotencyKey().startsWith("mock:")||!in.sourceRef().startsWith("mock:")||!in.targetRef().startsWith("mock:")||in.amountKrw()<=0)throw new IllegalArgumentException("MOCK_ONLY");
    return db.independent(()->{
      db.write("providerAccept",obj("providerKey",in.providerIdempotencyKey(),"transferId",in.transferId(),"scenario",in.mockScenario()));
      return result(db.one("provider",obj("providerKey",in.providerIdempotencyKey())));
    });
  }
  public Result lookupTransfer(String key){
    return db.independent(()->{
      Map<String,Object> p=db.one("providerLock",obj("providerKey",key));if(p==null)return null;
      String s=str(p,"status"),scenario=str(p,"scenario");
      if(s.equals("PROCESSING")){
        String settled=switch(scenario){case "INSUFFICIENT_FUNDS","RECIPIENT_REJECTED"->"FAILED";case "UNKNOWN","TIMEOUT_THEN_SUCCESS"->"UNKNOWN";case "DEBIT_ONLY"->"DEBIT_ONLY";default->"SUCCEEDED";};
        db.write("providerSettle",obj("providerKey",key,"status",settled));
      }else if(s.equals("UNKNOWN")&&scenario.equals("TIMEOUT_THEN_SUCCESS"))db.write("providerEvent",obj("providerKey",key,"status","SUCCEEDED"));
      return result(db.one("provider",obj("providerKey",key)));
    });
  }
  public Result normalizeEvent(String key,String code){
    if(!Set.of("SUCCESS","INSUFFICIENT_FUNDS","RECIPIENT_REJECTED","RETURNED","DEBIT_ONLY").contains(code))throw new IllegalArgumentException("fixture");
    return db.independent(()->{
      Map<String,Object> p=db.one("providerLock",obj("providerKey",key));if(p==null)throw fault(409,"OPENING_IN_PROGRESS","모의 제공자가 아직 요청을 접수하지 않았습니다.","POLL_STATUS");
      String next=switch(code){case "SUCCESS"->"SUCCEEDED";case "RETURNED"->"REVERSED";case "DEBIT_ONLY"->"DEBIT_ONLY";default->"FAILED";};
      String old=str(p,"status");
      if(old.equals("DEBIT_ONLY")&&next.equals("FAILED"))throw fault(409,"INVALID_FIXTURE_EVENT","출금만 확인된 거래를 실패로 확정할 수 없습니다.","POLL_STATUS");
      if(!Models.allows(old,next))throw fault(409,"INVALID_FIXTURE_EVENT","이 상태에서는 해당 모의 이벤트를 적용할 수 없습니다.","POLL_STATUS");
      if(!old.equals(next))db.write("providerEvent",obj("providerKey",key,"status",next));
      return result(db.one("provider",obj("providerKey",key)));
    });
  }
  Result result(Map<String,Object> p){
    String status=str(p,"status"),key=str(p,"provider_key");
    return new Result(key,status,Models.timestamp(p,"receipt_confirmed_at"),key+":"+p.get("event_version")+":"+status,status.equals("FAILED")?str(p,"scenario"):null);
  }
}
