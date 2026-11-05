package local.oripa;

import java.util.*;import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Exercises the actual worker against an isolated in-memory persistence double.
 * No JDBC, HTTP, production evidence, or bank credentials. Not a DB-atomicity test.
 */
class MockReconciliationTest {
 static class Harness {
  final UUID opening=UUID.randomUUID(),transfer=UUID.randomUUID(),owner=UUID.randomUUID();
  final String key="mock:reconcile:"+UUID.randomUUID();
  final Db db=mock(Db.class);final FinanceProvider provider=mock(FinanceProvider.class);
  final LedgerService ledger=mock(LedgerService.class);final SandboxBankService bank=mock(SandboxBankService.class);
  final Map<String,Object> o=new HashMap<>(),t=new HashMap<>();final Set<String> dedup=new HashSet<>();final List<String> cases=new ArrayList<>();
  final OutboxWorker worker;int grants=0,revokes=0,grantTasks=0;String lastRetry;
  Harness(String status){
   o.putAll(Map.of("opening_id",opening,"user_id",owner,"status",status.equals("DEBIT_ONLY")?"UNKNOWN":status,"idempotency_key",key,"amount_krw",1000));
   t.putAll(Map.of("transfer_id",transfer,"status",status,"provider_idempotency_key",key));
   when(db.tx(any())).thenAnswer(i->((Supplier<?>)i.getArgument(0)).get());
   when(db.one(anyString(),any())).thenAnswer(i->switch((String)i.getArgument(0)){case "lockOpening"->o;case "lockTransfer","transfer"->t;default->null;});
   when(db.write(anyString(),any())).thenAnswer(i->{String name=i.getArgument(0);Map<String,Object> p=i.getArgument(1);return switch(name){
    case "event"->dedup.add((String)p.get("dedup"))?1:0;
    case "transferState"->{t.put("status",p.get("status"));yield 1;}
    case "openingState"->{o.put("status",p.get("status"));yield 1;}
    case "case"->{cases.add((String)p.get("caseType"));yield 1;}
    case "revoke"->{revokes+=grants;grants=0;yield 1;}
    case "retry"->{lastRetry=(String)p.get("error");yield 1;}
    default->1;
   };});
   doAnswer(i->{grantTasks++;return null;}).when(ledger).task(any(),any(),eq("GRANT"),anyLong());
   worker=new OutboxWorker(db,provider,ledger,bank,false,0,0);
  }
  Map<String,Object> job(){return new HashMap<>(Map.of("opening_id",opening,"transfer_id",transfer,"outbox_id",UUID.randomUUID(),"task_type","STATUS_QUERY","token",UUID.randomUUID(),"attempt_count",1));}
  FinanceProvider.Result event(String status,String id,boolean receipt){return new FinanceProvider.Result(key,status,receipt?"2026-11-05T00:00:00Z":null,id,null);}
 }
 @Test void unknownRecoveryQueriesOriginalKeyAndNeverResubmits(){var h=new Harness("UNKNOWN");when(h.provider.lookupTransfer(h.key)).thenReturn(h.event("SUCCEEDED","receipt-1",true));h.worker.run(h.job());assertEquals("SUCCEEDED",h.t.get("status"));assertEquals("TRANSFER_SUCCEEDED",h.o.get("status"));assertEquals(1,h.grantTasks);verify(h.provider).lookupTransfer(h.key);verify(h.provider,never()).submitTransfer(any());verifyNoInteractions(h.bank);}
 @Test void missingAcceptanceDoesNotCreateAnotherTransfer(){var h=new Harness("UNKNOWN");when(h.provider.lookupTransfer(h.key)).thenReturn(null);h.worker.run(h.job());assertEquals("UNKNOWN",h.t.get("status"));assertEquals("ACCEPTANCE_UNKNOWN",h.lastRetry);verify(h.provider,never()).submitTransfer(any());assertEquals(0,h.grantTasks);}
 @Test void debitOnlyKeepsWaitingWithoutGrantOrSubmit(){var h=new Harness("DEBIT_ONLY");when(h.provider.lookupTransfer(h.key)).thenReturn(h.event("DEBIT_ONLY","debit-only",false));h.worker.run(h.job());assertEquals("DEBIT_ONLY",h.t.get("status"));assertEquals("UNKNOWN",h.o.get("status"));assertEquals(0,h.grantTasks);verify(h.provider,never()).submitTransfer(any());}
 @Test void debitOnlyCannotBeDeclaredFailed(){var h=new Harness("DEBIT_ONLY");h.worker.apply(h.opening,h.event("FAILED","late-failure",false));assertEquals("DEBIT_ONLY",h.t.get("status"));assertTrue(h.cases.contains("EVENT_CONFLICT"));assertEquals(0,h.grantTasks);}
 @Test void missingReceiptCannotCreateSuccessOrGrant(){var h=new Harness("UNKNOWN");h.worker.apply(h.opening,h.event("SUCCEEDED","missing-receipt",false));assertEquals("UNKNOWN",h.t.get("status"));assertTrue(h.cases.contains("EVENT_CONFLICT"));assertEquals(0,h.grantTasks);}
 @Test void repeatedEvidenceSchedulesGrantOnlyOnce(){var h=new Harness("UNKNOWN");var r=h.event("SUCCEEDED","stable-receipt",true);h.worker.apply(h.opening,r);h.worker.apply(h.opening,r);assertEquals(1,h.dedup.size());assertEquals(1,h.grantTasks);}
 @Test void syntheticConfirmedReturnRevokesWithoutDeletingHistory(){var h=new Harness("SUCCEEDED");h.o.put("status","GRANTED");h.grants=1;var r=h.event("REVERSED","mock-confirmed-return",false);h.worker.apply(h.opening,r);h.worker.apply(h.opening,r);assertEquals("REVERSED",h.t.get("status"));assertEquals("REVERSED",h.o.get("status"));assertEquals(0,h.grants);assertEquals(1,h.revokes);assertEquals(1,h.dedup.size());verify(h.db,never()).write(contains("delete"),any());}
 @Test void reversedNeverRegressesOnLateSuccess(){var h=new Harness("REVERSED");h.worker.apply(h.opening,h.event("SUCCEEDED","contradiction",true));assertEquals("REVERSED",h.t.get("status"));assertTrue(h.cases.contains("EVENT_CONFLICT"));assertEquals(0,h.grantTasks);}
}
