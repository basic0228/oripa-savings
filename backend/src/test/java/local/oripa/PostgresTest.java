package local.oripa;

import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;
import static local.oripa.Api.*;

/** Runs ONLY against explicitly configured dedicated PostgreSQL test DB. No H2 fallback. */
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.poll-delay-ms=0","oripa.grant-retry-ms=20"})
@org.junit.jupiter.api.extension.ExtendWith(OutboxIsolation.class)
@org.springframework.context.annotation.Import(RewardQuotaFixture.Configuration.class)
class PostgresTest {
  static final UUID USER=TestActors.DEMO;
  @Autowired com.fasterxml.jackson.databind.ObjectMapper json;
  @Autowired RewardQuotaFixture quotaFixture;
  @Autowired LedgerService ledger;@Autowired OutboxWorker worker;@Autowired Db db;@Autowired DataSource source;@Autowired TestRestTemplate http;
  Models.Create request(){return new Models.Create(UUID.fromString("30000000-0000-4000-8000-000000000001"),UUID.fromString("20000000-0000-4000-8000-000000000001"),UUID.fromString("40000000-0000-4000-8000-000000000001"),UUID.fromString("40000000-0000-4000-8000-000000000002"),UUID.randomUUID());}
  @BeforeEach void realPostgres()throws Exception{try(var c=source.getConnection()){assertEquals("PostgreSQL",c.getMetaData().getDatabaseProductName());assertEquals("oripa_mock_test",c.getCatalog());try(var p=c.prepareStatement("UPDATE oripa_mock.provider_outbox b SET status='DONE',claim_token=NULL,claimed_until=NULL,completed_at=now() FROM oripa_mock.opening o WHERE b.opening_id=o.opening_id AND b.status IN('PENDING','CLAIMED') AND o.status IN('GRANTED','REVEALED','REVERSED','FAILED')")){p.executeUpdate();}}TestActors.demo();quotaFixture.newDay(USER);ledger.scenario("SUCCESS");}
  @AfterEach void finishUnresolved(){Map<String,Object> p=db.one("pending",obj("user",USER));if(p!=null){UUID id=id(p,"opening_id");drain(2);try{worker.fixture(id,"SUCCESS");}catch(Exception ignored){}drain(3);}ledger.scenario("SUCCESS");}
  void drain(int n){for(int i=0;i<n;i++){Map<String,Object> j=worker.claim();if(j!=null)worker.run(j);}}
  String state(UUID id){return str(ledger.view(id),"openingStatus");}
  Map<String,Object> counts(UUID id){return db.one("diagnostics",obj("id",id));}
  long count(UUID id,String key){return ((Number)counts(id).get(key)).longValue();}
  UUID open(String scenario){ledger.scenario(scenario);return ledger.create(request()).id();}
  void settle(UUID id){for(int i=0;i<20&&!Set.of("GRANTED","REVEALED","FAILED","UNKNOWN","REVERSED").contains(state(id));i++)drain(1);}
  @Test void concurrentSameKeyCreatesOneTransferAndGrant()throws Exception{
    Models.Create r=request();ExecutorService pool=Executors.newFixedThreadPool(10);
    try{List<Future<UUID>> all=new ArrayList<>();for(int i=0;i<10;i++)all.add(pool.submit(()->TestActors.asDemo(()->ledger.create(r).id())));Set<UUID> ids=new HashSet<>();for(var f:all)ids.add(f.get(15,TimeUnit.SECONDS));assertEquals(1,ids.size());UUID id=ids.iterator().next();settle(id);assertEquals("GRANTED",state(id));assertEquals(1,count(id,"openings"));assertEquals(1,count(id,"transfers"));assertEquals(1,count(id,"draws"));assertEquals(1,count(id,"grants"));assertEquals(1,count(id,"provider_submissions"));ledger.reveal(id);ledger.reveal(id);assertEquals("REVEALED",state(id));assertEquals(1,count(id,"grants"));}finally{pool.shutdownNow();}
  }
  @Test void sameKeyDifferentPayloadIs409(){Models.Create r=request();UUID id=ledger.create(r).id();Models.Create changed=new Models.Create(r.packId(),r.packVersionId(),r.sourceAccountId(),UUID.fromString("40000000-0000-4000-8000-000000000003"),r.clientRequestId());Fault f=assertThrows(Fault.class,()->ledger.create(changed));assertEquals("IDEMPOTENCY_CONFLICT",f.code);assertEquals(409,f.status);settle(id);}
  @Test void unknownAndDebitOnlyBlockNewDebitsWithoutCards(){
    for(String scenario:List.of("UNKNOWN","DEBIT_ONLY")){UUID id=open(scenario);settle(id);assertEquals("UNKNOWN",state(id));assertEquals(0,count(id,"grants"));Fault f=assertThrows(Fault.class,()->ledger.create(request()));assertEquals("OPENING_IN_PROGRESS",f.code);drain(4);assertEquals(1,count(id,"provider_submissions"));if(scenario.equals("DEBIT_ONLY"))assertThrows(Fault.class,()->worker.fixture(id,"INSUFFICIENT_FUNDS"));worker.fixture(id,"SUCCESS");drain(5);assertEquals("GRANTED",state(id));}
  }
  @Test void failedTransferHasNoDrawOrGrant(){UUID id=open("INSUFFICIENT_FUNDS");settle(id);assertEquals("FAILED",state(id));assertEquals(0,count(id,"draws"));assertEquals(0,count(id,"grants"));}
  @Test void committedOutboxAndLostProviderResponseRecoverOneSubmission(){
    UUID id=open("SUCCESS");assertEquals("CREATED",state(id));assertEquals(0,count(id,"provider_submissions"));
    Map<String,Object> job=worker.claim();assertNotNull(job);
    db.tx(()->{db.one("lockOpening",obj("id",id));db.one("lockTransfer",obj("id",id));worker.states(id,"REQUESTED","REQUESTED",null,null,null);return null;});
    Map<String,Object> t=db.one("transfer",obj("id",id));
    worker.provider.submitTransfer(new FinanceProvider.TransferInput(Api.id(t,"transfer_id"),str(t,"provider_idempotency_key"),"mock:source-1","mock:target-1",1000,"SUCCESS"));
    // Simulate process losing the response before its ledger update. Same fixed key lookup.
    worker.run(job);settle(id);assertEquals("GRANTED",state(id));assertEquals(1,count(id,"provider_submissions"));
  }
  @Test void fixedDrawSurvivesGrantWriteFailureAndReversal()throws Exception{
    UUID id=open("GRANT_WRITE_FAILURE");drain(3);Map<String,Object> draw=db.one("draw",obj("id",id));assertNotNull(draw);assertEquals(0,count(id,"grants"));assertEquals("TRANSFER_SUCCEEDED",state(id));
    Thread.sleep(40);drain(6);assertEquals("GRANTED",state(id));assertEquals(draw.get("draw_id"),db.one("draw",obj("id",id)).get("draw_id"));assertEquals(1,count(id,"grants"));
    worker.fixture(id,"RETURNED");drain(3);assertEquals("REVERSED",state(id));assertEquals(0,count(id,"active_grants"));assertEquals(1,count(id,"draws"));assertEquals(1,count(id,"grants"));
  }
  @Test void delayedAndDuplicateEventsDoNotRegressSuccess(){UUID id=open("SUCCESS");settle(id);Map<String,Object> t=db.one("transfer",obj("id",id));String key=str(t,"provider_idempotency_key");worker.apply(id,new FinanceProvider.Result(key,"PROCESSING",null,"delayed-test-"+id,null));assertEquals("GRANTED",state(id));worker.apply(id,new FinanceProvider.Result(key,"FAILED",null,"contradiction-test-"+id,"TEST"));assertEquals("GRANTED",state(id));worker.fixture(id,"SUCCESS");assertEquals(1,count(id,"grants"));}
  @Test void accountUnknownForeignOwnershipAndVersionAreBlocked(){Models.Create r=request();Fault unknown=assertThrows(Fault.class,()->ledger.create(new Models.Create(r.packId(),r.packVersionId(),r.sourceAccountId(),UUID.fromString("40000000-0000-4000-8000-000000000003"),r.clientRequestId())));assertEquals("ACCOUNT_NOT_ELIGIBLE",unknown.code);assertEquals(404,assertThrows(Fault.class,()->ledger.ownedAccount(UUID.randomUUID())).status);assertEquals(404,assertThrows(Fault.class,()->ledger.view(UUID.randomUUID())).status);assertEquals("PACK_VERSION_CHANGED",assertThrows(Fault.class,()->ledger.create(new Models.Create(r.packId(),UUID.randomUUID(),r.sourceAccountId(),r.targetAccountId(),UUID.randomUUID()))).code);}
  @Test void strictHttpValidationAndLocalDemoBoundary()throws Exception{
    AuthClient client=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();
    assertEquals(201,client.register(email,password,"검수회원").status());assertEquals(200,client.login(email,password).status());
    Map<String,Object> body=request().json();body.put("amountKrw",1);var response=client.post("/openings",body);
    assertEquals(400,response.status());assertEquals("VALIDATION_ERROR",response.code());
    assertEquals(401,http.getForEntity("/api/v1/me/accounts",Map.class).getStatusCode().value());
    HttpHeaders headers=new HttpHeaders();headers.setOrigin("https://untrusted.example");assertEquals(403,http.exchange("/api/v1/me/accounts",HttpMethod.GET,new HttpEntity<>(headers),Map.class).getStatusCode().value());
  }
  @Test void grantRetryRacingReturnLeavesNoActiveCard() throws Exception {
    UUID oid=open("GRANT_WRITE_FAILURE");drain(3);
    Map<String,Object> fixed=db.one("draw",obj("id",oid));assertNotNull(fixed);
    Thread.sleep(40);Map<String,Object> job=worker.claim();assertNotNull(job);
    ExecutorService pool=Executors.newFixedThreadPool(2);
    try {
      Future<?> grant=pool.submit(()->worker.run(job));
      Future<?> returned=pool.submit(()->TestActors.asDemo(()->{worker.fixture(oid,"RETURNED");return null;}));
      grant.get(10,TimeUnit.SECONDS);returned.get(10,TimeUnit.SECONDS);
      assertEquals("REVERSED",state(oid));assertEquals(0,count(oid,"active_grants"));
      assertTrue(count(oid,"grants")<=1);assertEquals(1,count(oid,"draws"));
      assertEquals(fixed.get("draw_id"),db.one("draw",obj("id",oid)).get("draw_id"));
    } finally {pool.shutdownNow();}
  }
  long monthly(String month){return ((Number)ledger.history(month,null,null,100).get("mockMonthTotalKrw")).longValue();}
  UUID receiptAt(String timestamp) throws Exception {
    UUID oid=open("SUCCESS");drain(1);
    Map<String,Object> transfer=db.one("transfer",obj("id",oid));
    try(var c=source.getConnection();var p=c.prepareStatement("UPDATE oripa_mock.mock_provider_transfer SET status='SUCCEEDED',receipt_confirmed_at=?,event_version=event_version+1 WHERE provider_key=?")){
      p.setObject(1,java.time.OffsetDateTime.parse(timestamp));p.setString(2,str(transfer,"provider_idempotency_key"));assertEquals(1,p.executeUpdate());
    }
    settle(oid);assertEquals("GRANTED",state(oid));return oid;
  }
  @Test void postgresKstMonthAndReturnedPrincipalAreCorrect() throws Exception {
    long sep=monthly("2026-09"),oct=monthly("2026-10");
    UUID before=receiptAt("2026-09-30T14:59:59Z"),after=receiptAt("2026-09-30T15:00:00Z");
    assertEquals(sep+1000,monthly("2026-09"));assertEquals(oct+1000,monthly("2026-10"));
    worker.fixture(before,"RETURNED");assertEquals(sep,monthly("2026-09"));assertEquals(oct+1000,monthly("2026-10"));
    worker.fixture(after,"RETURNED");assertEquals(oct,monthly("2026-10"));
  }
  @Test void expiredConsentAndActualForeignRowsAreRejected() throws Exception {
    UUID sourceId=request().sourceAccountId();
    try(var c=source.getConnection();var p=c.prepareStatement("UPDATE oripa_mock.user_consent SET status=? WHERE user_id=? AND account_id=? AND consent_type='TRANSFER'")){
      p.setString(1,"EXPIRED");p.setObject(2,USER);p.setObject(3,sourceId);assertEquals(1,p.executeUpdate());
      try {assertEquals("CONSENT_EXPIRED",assertThrows(Fault.class,()->ledger.create(request())).code);}
      finally {p.setString(1,"ACTIVE");p.executeUpdate();}
    }
    UUID user=UUID.randomUUID(),sourceAccount=UUID.randomUUID(),targetAccount=UUID.randomUUID(),opening=UUID.randomUUID();
    try(var c=source.getConnection()){
      c.setAutoCommit(false);
      try {
        try(var p=c.prepareStatement("INSERT INTO oripa_mock.app_user(user_id,identity_ref,status) VALUES(?,?,'ACTIVE')")){p.setObject(1,user);p.setString(2,"mock:foreign-test-"+user);p.executeUpdate();}
        for(int i=0;i<2;i++)try(var p=c.prepareStatement("INSERT INTO oripa_mock.linked_account(account_id,user_id,account_role,bank_code,account_type,account_mask,provider_account_ref,link_status) VALUES(?,?,?,'MOCKTEST','DEMAND','test ****',?,'ACTIVE')")){p.setObject(1,i==0?sourceAccount:targetAccount);p.setObject(2,user);p.setString(3,i==0?"WITHDRAWAL":"SAVINGS");p.setString(4,"mock:foreign-"+(i==0?sourceAccount:targetAccount));p.executeUpdate();}
        try(var p=c.prepareStatement("INSERT INTO oripa_mock.opening(opening_id,user_id,pack_version_id,source_account_id,target_account_id,source_display_snapshot,target_display_snapshot,amount_krw,client_request_id,request_payload_hash,idempotency_key) VALUES(?,?,?,?,?,'mock source','mock target',1000,?,?,?)")){p.setObject(1,opening);p.setObject(2,user);p.setObject(3,request().packVersionId());p.setObject(4,sourceAccount);p.setObject(5,targetAccount);p.setObject(6,UUID.randomUUID());p.setBytes(7,request().hash());p.setString(8,"mock:"+opening);p.executeUpdate();}
        try(var p=c.prepareStatement("INSERT INTO oripa_mock.transfer(transfer_id,opening_id,provider_idempotency_key,route_type) VALUES(?,?,?,'DIRECT')")){p.setObject(1,UUID.randomUUID());p.setObject(2,opening);p.setString(3,"mock:"+opening);p.executeUpdate();}
        c.commit();
      } catch(Exception ex){c.rollback();throw ex;}
    }
    AuthClient member=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();
    assertEquals(201,member.register(email,password,"소유검수").status());assertEquals(200,member.login(email,password).status());
    assertEquals(404,member.get("/openings/"+opening).status());
    assertEquals(404,member.post("/me/accounts",obj("fixtureAccountId",sourceAccount,"role","SOURCE")).status());
  }

}
