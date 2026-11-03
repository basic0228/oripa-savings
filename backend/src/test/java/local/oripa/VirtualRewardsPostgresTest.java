package local.oripa;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static local.oripa.Api.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.poll-delay-ms=0","oripa.grant-retry-ms=10"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(OutboxIsolation.class)
@org.springframework.context.annotation.Import(RewardQuotaFixture.Configuration.class)
class VirtualRewardsPostgresTest {
 @Autowired RewardQuotaFixture quotaFixture;
 @Autowired LedgerService ledger;@Autowired OutboxWorker worker;@Autowired Db db;@Autowired JdbcTemplate jdbc;
 final UUID pack=UUID.fromString("30000000-0000-4000-8000-000000000001"),oldVersion=UUID.fromString("20000000-0000-4000-8000-000000000001");
 UUID sid,a,b,empty,c1,c2,c3,version,legacy;Models.Create legacyRequest;Object oldCard;List<Map<String,Object>> previous,pausedJobs;
 Map<String,Object> grant(UUID id){return (Map<String,Object>)ledger.view(id).get("grant");}
 void drain(int n){for(int i=0;i<n;i++){var job=worker.claim();if(job!=null)worker.run(job);}}
 void settle(UUID id){for(int i=0;i<35&&!Set.of("GRANTED","REVEALED","FAILED","UNKNOWN").contains(str(ledger.view(id),"openingStatus"));i++)drain(1);}
 Models.Create request(UUID source,UUID key){return new Models.Create(pack,version,UUID.fromString("40000000-0000-4000-8000-000000000001"),UUID.fromString("40000000-0000-4000-8000-000000000002"),key,source);}
 @BeforeAll void setup(){
  assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));TestActors.demo();quotaFixture.newDay(TestActors.DEMO);ledger.scenario("SUCCESS");
  previous=jdbc.queryForList("select * from pack_active_version");pausedJobs=jdbc.queryForList("select outbox_id,next_attempt_at from provider_outbox where status='PENDING'");jdbc.update("update provider_outbox set next_attempt_at=now()+interval '1 day' where status='PENDING'");
  legacyRequest=new Models.Create(pack,oldVersion,UUID.fromString("40000000-0000-4000-8000-000000000001"),UUID.fromString("40000000-0000-4000-8000-000000000002"),UUID.randomUUID());legacy=ledger.create(legacyRequest).id();settle(legacy);oldCard=grant(legacy).get("card");
  sid=UUID.randomUUID();a=UUID.randomUUID();b=UUID.randomUUID();empty=UUID.randomUUID();c1=UUID.randomUUID();c2=UUID.randomUUID();c3=UUID.randomUUID();UUID series=UUID.randomUUID(),boxA=UUID.randomUUID(),boxB=UUID.randomUUID(),boxEmpty=UUID.randomUUID();
  jdbc.update("insert into catalog_snapshot values (?,md5(?::text)||md5(?::text),'TRADING_CARD_MANAGER',null,now())",sid,sid.toString(),sid.toString());
  jdbc.update("insert into catalog_series values (?,?,1,'Reward test series','{}')",sid,series);
  int n=0;for(UUID box:List.of(boxA,boxB,boxEmpty))jdbc.update("insert into catalog_box values (?,?,?,?,?,'{}')",sid,box,++n,series,"Test box "+n);
  n=0;for(UUID cp:List.of(a,b,empty))jdbc.update("insert into catalog_pack values (?,?,?,?,?,'{}')",sid,cp,++n,n==1?boxA:n==2?boxB:boxEmpty,"Test pack "+n);
  n=0;for(UUID card:List.of(c1,c2,c3)){int i=++n;jdbc.update("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,name,language,original_rarity,card_number,payload) values (?,?,?,'SYNTHETIC',?,'KOR',?,? ,jsonb_build_object('imageUrl',?::text))",sid,card,i,"Virtual card "+i,i==1?"":i==2?"C":"SR","TEST "+i,"https://cards.image.pokemonkorea.co.kr/virtual-"+i+".jpg?omit=1");jdbc.update("insert into catalog_inclusion values (?,?,?,?, '{}')",sid,i,card,i<3?boxA:boxB);}
  assertEquals(3,jdbc.queryForObject("select prepare_catalog_rewards(?)",Integer.class,sid));version=jdbc.queryForObject("select pack_version_id from pack_active_version where pack_id=?",UUID.class,pack);
 }
 @BeforeEach void actor(){TestActors.demo();quotaFixture.newDay(TestActors.DEMO);ledger.scenario("SUCCESS");}
 @AfterEach void finish(){TestActors.demo();var pending=db.one("pending",obj("user",TestActors.DEMO));if(pending!=null){try{worker.fixture(id(pending,"opening_id"),"SUCCESS");}catch(Exception ignored){}drain(30);}ledger.scenario("SUCCESS");}
 @AfterAll void restore(){for(var row:previous)jdbc.update("update pack_active_version set pack_version_id=? where pack_id=?",row.get("pack_version_id"),row.get("pack_id"));for(var row:pausedJobs)jdbc.update("update provider_outbox set next_attempt_at=? where outbox_id=? and status='PENDING'",row.get("next_attempt_at"),row.get("outbox_id"));}
 @Test void sourceRelationsAmountsAndEqualWeightsAreExplicit(){
  var detail=ledger.detail(pack,a);assertEquals(1000L,((Number)detail.get("amountKrw")).longValue());assertEquals(2,((List<?>)detail.get("cards")).size());assertEquals(2,((List<?>)detail.get("sourcePacks")).size());assertEquals("PENDING_EXTERNAL_VIRTUAL_REFERENCE",detail.get("rightsStatus"));
  for(Object raw:(List<?>)detail.get("weights")){var w=(Map<?,?>)raw;assertEquals(1,((Number)w.get("weight")).intValue());assertEquals(0.5,((Number)w.get("probability")).doubleValue());}
  assertEquals(1,((List<?>)ledger.detail(pack,b).get("cards")).size());assertEquals(422,assertThrows(Fault.class,()->ledger.detail(pack,empty)).status);
  assertEquals(List.of(1000L,5000L,10000L),ledger.packs().stream().map(p->((Number)p.get("amountKrw")).longValue()).toList());
 }
 @Test void fixedSourceIdentityAndImageSurviveRevealAndCollection(){
  UUID oid=ledger.create(request(a,UUID.randomUUID())).id();settle(oid);var card=(Map<String,Object>)grant(oid).get("card");UUID source=UUID.fromString(card.get("sourceCardId").toString());assertTrue(Set.of(c1,c2).contains(source));assertEquals(sid,card.get("sourceSnapshotId"));assertEquals("PENDING",card.get("rightsStatus"));assertEquals("Virtual card "+(source.equals(c1)?1:2),card.get("name"));assertEquals("https://cards.image.pokemonkorea.co.kr/virtual-"+(source.equals(c1)?1:2)+".jpg",card.get("imageUrl"));
  Object fixed=new HashMap<>(card);ledger.reveal(oid);ledger.reveal(oid);assertEquals(fixed,grant(oid).get("card"));assertTrue(ledger.collection(null,null).stream().anyMatch(g->fixed.equals(g.get("card"))));assertEquals(1L,((Number)db.one("diagnostics",obj("id",oid)).get("grants")).longValue());
 }
 @Test void concurrentRequestAndChangedSourceKeepOneDrawAndGrant()throws Exception{
  var r=request(a,UUID.randomUUID());ExecutorService threads=Executors.newFixedThreadPool(10);try{var jobs=new ArrayList<Future<UUID>>();for(int i=0;i<10;i++)jobs.add(threads.submit(()->TestActors.asDemo(()->ledger.create(r).id())));Set<UUID> ids=new HashSet<>();for(var job:jobs)ids.add(job.get(20,TimeUnit.SECONDS));assertEquals(1,ids.size());UUID oid=ids.iterator().next();settle(oid);var counts=db.one("diagnostics",obj("id",oid));for(String key:List.of("openings","transfers","draws","grants","provider_submissions"))assertEquals(1L,((Number)counts.get(key)).longValue(),key);assertEquals("IDEMPOTENCY_CONFLICT",assertThrows(Fault.class,()->ledger.create(request(b,r.clientRequestId()))).code);}finally{threads.shutdownNow();}
 }
 @Test void oldGrantsAndReplayRemainUnchangedButOldVersionCannotCreateAgain(){assertEquals(oldCard,grant(legacy).get("card"));assertFalse(ledger.create(legacyRequest).fresh());assertEquals("PACK_VERSION_CHANGED",assertThrows(Fault.class,()->ledger.create(new Models.Create(pack,oldVersion,legacyRequest.sourceAccountId(),legacyRequest.targetAccountId(),UUID.randomUUID()))).code);}
 @Test void databaseRejectsCardOutsideSelectedPackAndIdentityMutation(){
  UUID oid=ledger.create(request(a,UUID.randomUUID())).id();drain(2);assertEquals("TRANSFER_SUCCEEDED",ledger.view(oid).get("openingStatus"));
  UUID outside=jdbc.queryForObject("select card_id from reward_catalog_card where snapshot_id=? and source_card_id=?",UUID.class,sid,c3),asset=jdbc.queryForObject("select asset_id from reward_catalog_card where card_id=?",UUID.class,outside);
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("insert into card_draw_result(draw_id,opening_id,user_id,pack_version_id,card_id,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot,algorithm_version) values (?,?,?,?,?,'wrong','wrong',?,'test')",UUID.randomUUID(),oid,TestActors.DEMO,version,outside,asset));
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update opening set catalog_pack_id=? where opening_id=?",b,oid));
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update reward_catalog_card set image_url=null where card_id=?",outside));drain(5);assertEquals("GRANTED",ledger.view(oid).get("openingStatus"));
 }
 @Test void delayedGrantReusesSnapshotWhileFailureAndUnknownGrantNothing()throws Exception{
  ledger.scenario("GRANT_WRITE_FAILURE");UUID oid=ledger.create(request(b,UUID.randomUUID())).id();drain(3);var draw=db.one("draw",obj("id",oid));assertNotNull(draw);Thread.sleep(25);drain(8);assertEquals(draw.get("draw_id"),db.one("draw",obj("id",oid)).get("draw_id"));assertEquals(c3,((Map<?,?>)grant(oid).get("card")).get("sourceCardId"));
  ledger.scenario("INSUFFICIENT_FUNDS");UUID failed=ledger.create(request(a,UUID.randomUUID())).id();settle(failed);assertEquals("FAILED",ledger.view(failed).get("openingStatus"));assertNull(grant(failed));
  ledger.scenario("UNKNOWN");UUID unknown=ledger.create(request(a,UUID.randomUUID())).id();settle(unknown);assertEquals("UNKNOWN",ledger.view(unknown).get("openingStatus"));assertNull(grant(unknown));assertEquals("OPENING_IN_PROGRESS",assertThrows(Fault.class,()->ledger.create(request(b,UUID.randomUUID()))).code);worker.fixture(unknown,"SUCCESS");drain(8);worker.fixture(unknown,"RETURNED");assertEquals("REVOKED",grant(unknown).get("status"));
 }
}
