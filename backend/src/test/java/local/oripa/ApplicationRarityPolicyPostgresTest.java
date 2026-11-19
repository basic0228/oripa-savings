package local.oripa;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static local.oripa.Api.*;

/** Actual opening/outbox/draw/grant integration, only in the disposable MOCK PostgreSQL database. */
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.poll-delay-ms=0","oripa.grant-retry-ms=1","oripa.inactive-rarity-drafts-enabled=true","oripa.application-rarity-enabled=true"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(OutboxIsolation.class)
@org.springframework.context.annotation.Import(RewardQuotaFixture.Configuration.class)
class ApplicationRarityPolicyPostgresTest {
 @Autowired JdbcTemplate jdbc;@Autowired Db db;@Autowired LedgerService ledger;@Autowired OutboxWorker worker;@Autowired InactiveRarityPolicyService drafts;@Autowired ApplicationRarityPolicyService application;@Autowired CollectionUpgradeService upgrades;@Autowired OriginalRewards originals;@Autowired DailyRewardQuota quota;@Autowired RewardQuotaFixture quotaFixture;@Autowired TestRestTemplate http;@Autowired ObjectMapper json;@Autowired FinanceProvider provider;@Autowired SandboxBankService sandbox;
 UUID snapshot,catalog,pack=UUID.randomUUID(),version=UUID.randomUUID(),binding,proposal,previousCatalog,user,source,target;List<Map<String,Object>> priorActive;List<Map<String,Object>> sourceCards;AuthClient client;int versionNo=1;
 <T>T as(Supplier<T> action){var old=SecurityContextHolder.getContext();try{var context=SecurityContextHolder.createEmptyContext();context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new SecurityConfig.Member(user,"fixture@example.invalid","Fixture"),null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));SecurityContextHolder.setContext(context);return action.get();}finally{SecurityContextHolder.setContext(old);}}
 @BeforeAll void fixture()throws Exception{
  assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));priorActive=jdbc.queryForList("select * from pack_active_version order by pack_id");previousCatalog=jdbc.queryForObject("select snapshot_id from catalog_current",UUID.class);
  var audit=InactiveRarityPolicyTest.audited().stream().filter(r->r.get(1).asText().equals("BW1W")).findFirst().orElseThrow();snapshot=UUID.fromString(PackRarityMetadata.INSTANCE.reference.path("sourceSnapshotId").asText());catalog=UUID.fromString(audit.get(0).asText());sourceCards=InactiveRarityPolicyTest.cards(audit);UUID series=UUID.randomUUID(),box=UUID.randomUUID();
  jdbc.update("insert into catalog_snapshot values (?,md5(?::text)||md5(?::text),'TRADING_CARD_MANAGER',?,now()) ON CONFLICT(snapshot_id) DO NOTHING",snapshot,snapshot.toString(),snapshot.toString(),previousCatalog);
  jdbc.update("insert into catalog_series values (?,?,9000001,'Synthetic application rarity fixture','{}')",snapshot,series);jdbc.update("insert into catalog_box values (?,?,9000001,?,'Synthetic application rarity fixture','{}')",snapshot,box,series);jdbc.update("insert into catalog_pack values (?,?,9000001,?,'Synthetic application rarity fixture','{}')",snapshot,catalog,box);
  Map<String,UUID> rarityIds=new HashMap<>();int sequence=9000000;
  for(var row:sourceCards){sequence++;String label=row.get("original_rarity").toString();UUID rarity=rarityIds.get(label);if(rarity==null){rarity=UUID.randomUUID();rarityIds.put(label,rarity);jdbc.update("insert into rarity values (?,?,?,?)",rarity,"APPTEST-"+pack.toString().substring(0,8)+"-"+label,label,100+rarityIds.size());}
   jdbc.update("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,name,language,original_rarity,card_number,payload) values (?,?,?,'SYNTHETIC_AGGREGATE_TEST',?,'KOR',?,?,?::jsonb)",snapshot,row.get("id"),sequence,row.get("name"),label,row.get("card_number"),json.writeValueAsString(obj("imageUrl",row.get("image_url"))));jdbc.update("insert into catalog_inclusion values (?,?,?,?, '{}')",snapshot,sequence,row.get("id"),box);
   UUID appCard=UUID.randomUUID(),asset=UUID.randomUUID();jdbc.update("insert into media_asset(asset_id,storage_key,mime_type,rights_status,rights_ref,virtual_reference,reference_url) values (?,?,'image/reference','PENDING','Synthetic disposable test',true,?)",asset,"app-fixture:"+asset,row.get("image_url"));jdbc.update("insert into card_catalog(card_id,card_code,name,rarity_id,asset_id,status) values (?,?,?,?,?,'ACTIVE')",appCard,"APPTEST-"+appCard,row.get("name"),rarity,asset);jdbc.update("insert into reward_catalog_card(card_id,asset_id,snapshot_id,source_card_id,image_url,original_rarity,language,card_number) values (?,?,?,?,?,?,'KOR',?)",appCard,asset,snapshot,row.get("id"),row.get("image_url"),label,row.get("card_number"));row.put("application_id",appCard);row.put("asset_id",asset);
  }
  jdbc.update("update catalog_current set snapshot_id=?",snapshot);proposal=drafts.persist(catalog).policyId();jdbc.update("insert into pack(pack_id,pack_code,status,sort_order) values (?,?,'DRAFT',99999)",pack,"APP-RARITY-"+pack);createVersion(version,versionNo);jdbc.update("insert into fixed_catalog_pack_version values (?,?,?)",version,snapshot,catalog);
  binding=application.bindDraft(version,catalog,proposal);assertEquals(0,jdbc.queryForObject("select count(*) from pack_active_version where pack_id=?",Integer.class,pack));assertNull(jdbc.queryForObject("select published_at from pack_version where pack_version_id=?",java.sql.Timestamp.class,version));assertEquals("DRAFT",jdbc.queryForObject("select status from pack where pack_id=?",String.class,pack));assertNotEquals(proposal,binding);
  // Explicit test-only publication of a NEW fixture pack, never switching any existing user's pack.
  jdbc.update("insert into pack_active_version values (?,?)",pack,version);jdbc.update("update pack_version set published_at=now() where pack_version_id=?",version);jdbc.update("update pack set status='LIVE' where pack_id=?",pack);
 }
 void createVersion(UUID id,int number){jdbc.update("insert into pack_version(pack_version_id,pack_id,version_no,title,amount_krw,cover_asset_id,starts_at) values (?,?,?,'Synthetic application policy',1000,'50000000-0000-4000-8000-000000000001',now())",id,pack,number);jdbc.update("insert into reward_pack_version values (?,?,'20000000-0000-4000-8000-000000000001','UNIFORM_CARD_WEIGHT_V1')",id,snapshot);for(var row:sourceCards)jdbc.update("insert into pack_card_pool values (?,?,1,?,?,?)",id,row.get("application_id"),row.get("name"),row.get("original_rarity"),row.get("asset_id"));}
 @BeforeEach void member()throws Exception{client=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();var response=client.register(email,password,"Fixture");assertEquals(201,response.status());user=UUID.fromString(response.data().get("id").toString());assertEquals(200,client.login(email,password).status());as(()->{ledger.scenario("SUCCESS");var accounts=ledger.accounts();source=(UUID)accounts.stream().filter(a->"SOURCE".equals(a.get("role"))).findFirst().orElseThrow().get("id");target=(UUID)accounts.stream().filter(a->"TARGET".equals(a.get("role"))&&"ELIGIBLE".equals(a.get("depositCapability"))).findFirst().orElseThrow().get("id");return null;});}
 @AfterAll void restore(){jdbc.update("update catalog_current set snapshot_id=?",previousCatalog);jdbc.update("update pack set status='DRAFT' where pack_id=?",pack);assertEquals(priorActive,jdbc.queryForList("select * from pack_active_version where pack_id<>? order by pack_id",pack));SecurityContextHolder.clearContext();}
 Models.Create request(UUID key){return new Models.Create(pack,version,source,target,key,catalog,binding);}
 Map<String,Object> view(UUID id){return as(()->ledger.view(id));}
 void drain(){var job=worker.claim();if(job!=null)worker.run(job);}
 void settle(UUID id)throws Exception{for(int i=0;i<35&&!Set.of("GRANTED","FAILED","UNKNOWN").contains(view(id).get("openingStatus"));i++){drain();Thread.sleep(5);}}
 @Test void actualOpeningOutboxDrawEvidenceGrantAndConcurrentReplay()throws Exception{
  var detail=as(()->ledger.detail(pack,catalog));var summary=as(()->ledger.packs()).stream().filter(p->pack.equals(p.get("id"))).findFirst().orElseThrow();assertEquals(detail.get("cardCount"),summary.get("cardCount"));assertEquals(binding,summary.get("probabilityVersionId"));assertEquals(InactiveRarityPolicy.MODE,summary.get("probabilityPolicy"));
  var request=request(UUID.randomUUID());ExecutorService pool=Executors.newFixedThreadPool(4);Set<UUID> openings=new HashSet<>();try{List<Future<UUID>> jobs=new ArrayList<>();for(int i=0;i<4;i++)jobs.add(pool.submit(()->as(()->ledger.create(request).id())));for(var job:jobs)openings.add(job.get(30,TimeUnit.SECONDS));}finally{pool.shutdownNow();}assertEquals(1,openings.size());UUID opening=openings.iterator().next();settle(opening);assertEquals("GRANTED",view(opening).get("openingStatus"));UUID draw=jdbc.queryForObject("select draw_id from card_draw_result where opening_id=?",UUID.class,opening);assertTrue(application.verifyDraw(draw));var replay=db.one("applicationRarityReplay",obj("draw",draw));assertNotNull(replay);assertEquals(binding,replay.get("binding_id"));var observed=(Map<?,?>)view(opening).get("grant");var frozen=InactiveRarityPolicy.validate(drafts.load((UUID)replay.get("source_policy_id")));var candidate=java.util.stream.StreamSupport.stream(frozen.path("candidates").spliterator(),false).filter(c->c.path("sourceCardId").asText().equals(replay.get("source_card_id").toString())).findFirst().orElseThrow();
  assertNotNull(observed.get("collectorPoints"),"A verified frozen rank must award points");
  assertEquals(Math.min(1+candidate.path("rank").asInt(),5),((Number)observed.get("collectorPoints")).intValue());
  var ranking=new CollectorRanking(db);var grantedAt=java.time.Instant.parse(observed.get("grantedAt").toString());var dayScores=ranking.day(grantedAt,false,List.of(user));assertEquals(1,dayScores.size());assertEquals(1L,((Number)dayScores.get(0).get("rank")).longValue());assertTrue(ranking.day(grantedAt,true,List.of(user)).isEmpty());assertTrue(ranking.day(grantedAt,false,List.of(UUID.randomUUID())).isEmpty());assertEquals(ApplicationRarityPolicyService.ALGORITHM,jdbc.queryForObject("select algorithm_version from card_draw_result where draw_id=?",String.class,draw));
  assertEquals("MOCK",jdbc.queryForObject("select provider_code from transfer where opening_id=?",String.class,opening));assertEquals(0,jdbc.queryForObject("select count(*) from sandbox_bank_transfer where opening_id=?",Integer.class,opening));assertFalse(as(()->ledger.create(request)).fresh());as(()->ledger.reveal(opening));assertEquals(draw,jdbc.queryForObject("select draw_id from card_draw_result where opening_id=?",UUID.class,opening));for(String field:List.of("openings","transfers","draws","grants","provider_submissions"))assertEquals(1L,((Number)db.one("diagnostics",obj("id",opening)).get(field)).longValue());
 }
 @Test void disabledGuardDraftIdAttackAndStaleVersionCannotCreateTransfer(){var off=new ApplicationRarityPolicyService(db,drafts,false);assertEquals("RARITY_POLICY_INACTIVE",assertThrows(Fault.class,()->off.available(version,catalog)).code);var disabledLedger=new LedgerService(db,upgrades,originals,quota,off);assertEquals("RARITY_POLICY_INACTIVE",as(()->assertThrows(Fault.class,()->disabledLedger.create(request(UUID.randomUUID())))).code);
  assertEquals("PACK_VERSION_CHANGED",as(()->assertThrows(Fault.class,()->ledger.create(new Models.Create(pack,version,source,target,UUID.randomUUID(),catalog,proposal)))).code);
  UUID stale=UUID.randomUUID();createVersion(stale,++versionNo);assertEquals("PACK_VERSION_CHANGED",as(()->assertThrows(Fault.class,()->ledger.create(new Models.Create(pack,stale,source,target,UUID.randomUUID(),catalog,binding)))).code);assertEquals(0,jdbc.queryForObject("select count(*) from opening where user_id=?",Integer.class,user));
 }
 @Test void driftAndIncompleteDraftPoolsRejectBeforePublication(){UUID drift=UUID.randomUUID();createVersion(drift,++versionNo);jdbc.update("update pack_card_pool set card_name_snapshot='Changed source identity' where pack_version_id=? and card_id=?",drift,sourceCards.get(0).get("application_id"));assertThrows(IllegalArgumentException.class,()->application.bindDraft(drift,catalog,proposal));UUID incomplete=UUID.randomUUID();createVersion(incomplete,++versionNo);jdbc.update("delete from pack_card_pool where pack_version_id=? and card_id=?",incomplete,sourceCards.get(0).get("application_id"));assertThrows(IllegalArgumentException.class,()->application.bindDraft(incomplete,catalog,proposal));assertEquals(version,jdbc.queryForObject("select pack_version_id from pack_active_version where pack_id=?",UUID.class,pack));}
 @Test void delayedGrantRetriesReuseFrozenDrawAndFailedTransferNeverDraws()throws Exception{as(()->{ledger.scenario("GRANT_WRITE_FAILURE");return null;});UUID opening=as(()->ledger.create(request(UUID.randomUUID())).id());for(int i=0;i<20&&db.one("draw",obj("id",opening))==null;i++)drain();var drawn=db.one("draw",obj("id",opening));assertNotNull(drawn);UUID draw=(UUID)drawn.get("draw_id");assertTrue(application.verifyDraw(draw));Thread.sleep(25);
  var off=new ApplicationRarityPolicyService(db,drafts,false);var disabledLedger=new LedgerService(db,upgrades,originals,quota,off);var disabledWorker=new OutboxWorker(db,provider,disabledLedger,sandbox,false,0,1);var beforeEvidence=new HashMap<>(db.one("applicationRarityReplay",obj("draw",draw)));var retry=disabledWorker.claim();assertNotNull(retry);assertEquals(opening,retry.get("opening_id"));assertEquals("GRANT",retry.get("task_type"));assertEquals("RARITY_POLICY_INACTIVE",assertThrows(Fault.class,()->disabledWorker.run(retry)).code);assertNull(view(opening).get("grant"));assertEquals(beforeEvidence,db.one("applicationRarityReplay",obj("draw",draw)));assertEquals(1L,((Number)db.one("diagnostics",obj("id",opening)).get("provider_submissions")).longValue());disabledWorker.retry(retry,0,"TEST_FEATURE_OFF");settle(opening);assertEquals("GRANTED",view(opening).get("openingStatus"));assertEquals(draw,db.one("draw",obj("id",opening)).get("draw_id"));assertTrue(application.verifyDraw(draw));
  as(()->{ledger.scenario("INSUFFICIENT_FUNDS");return null;});UUID failed=as(()->ledger.create(request(UUID.randomUUID())).id());settle(failed);assertEquals("FAILED",view(failed).get("openingStatus"));assertNull(db.one("draw",obj("id",failed)));assertNull(view(failed).get("grant"));
 }
 @Test void disabledAfterTransferSuccessBlocksFirstDrawWithoutResubmitting()throws Exception {
  UUID opening=as(()->ledger.create(request(UUID.randomUUID())).id());for(int i=0;i<15&&!"TRANSFER_SUCCEEDED".equals(view(opening).get("openingStatus"));i++)drain();assertEquals("TRANSFER_SUCCEEDED",view(opening).get("openingStatus"));assertNull(db.one("draw",obj("id",opening)));
  var disabledLedger=new LedgerService(db,upgrades,originals,quota,new ApplicationRarityPolicyService(db,drafts,false));var disabledWorker=new OutboxWorker(db,provider,disabledLedger,sandbox,false,0,1);var job=disabledWorker.claim();assertNotNull(job);assertEquals("GRANT",job.get("task_type"));assertEquals("RARITY_POLICY_INACTIVE",assertThrows(Fault.class,()->disabledWorker.run(job)).code);assertNull(db.one("draw",obj("id",opening)));assertNull(view(opening).get("grant"));assertEquals(1L,((Number)db.one("diagnostics",obj("id",opening)).get("provider_submissions")).longValue());disabledWorker.retry(job,0,"TEST_FEATURE_OFF");settle(opening);assertEquals("GRANTED",view(opening).get("openingStatus"));
 }


 @Test void disabledBeforeSubmitStillCompletesTransferButBlocksDrawUntilApplicationResumes()throws Exception {
  UUID opening=as(()->ledger.create(request(UUID.randomUUID())).id());
  assertEquals("CREATED",view(opening).get("openingStatus"));
  assertEquals(0L,((Number)db.one("diagnostics",obj("id",opening)).get("provider_submissions")).longValue());
  var originalBinding=new HashMap<>(application.opening(opening));
  var disabledLedger=new LedgerService(db,upgrades,originals,quota,new ApplicationRarityPolicyService(db,drafts,false));
  var disabledWorker=new OutboxWorker(db,provider,disabledLedger,sandbox,false,0,1);
  // This flag gates application-policy reads/draws, NOT transfer submission or settlement.
  for(int i=0;i<30&&!"TRANSFER_SUCCEEDED".equals(view(opening).get("openingStatus"));i++){
   var job=disabledWorker.claim();if(job!=null){assertEquals(opening,job.get("opening_id"));assertNotEquals("GRANT",job.get("task_type"));disabledWorker.run(job);}Thread.sleep(5);
  }
  assertEquals("TRANSFER_SUCCEEDED",view(opening).get("openingStatus"));
  assertEquals(1L,((Number)db.one("diagnostics",obj("id",opening)).get("provider_submissions")).longValue());
  assertNull(db.one("draw",obj("id",opening)));assertNull(view(opening).get("grant"));
  var blocked=disabledWorker.claim();assertNotNull(blocked);assertEquals(opening,blocked.get("opening_id"));assertEquals("GRANT",blocked.get("task_type"));
  assertEquals("RARITY_POLICY_INACTIVE",assertThrows(Fault.class,()->disabledWorker.run(blocked)).code);
  assertNull(db.one("draw",obj("id",opening)));assertEquals(originalBinding,application.opening(opening));
  disabledWorker.retry(blocked,0,"TEST_DISABLED_BEFORE_SUBMIT");
  var storageDisabled=new InactiveRarityPolicyService(db,false);
  var resumedPolicy=new ApplicationRarityPolicyService(db,storageDisabled,true);
  var resumedWorker=new OutboxWorker(db,provider,new LedgerService(db,upgrades,originals,quota,resumedPolicy),sandbox,false,0,1);
  for(int i=0;i<30&&!"GRANTED".equals(view(opening).get("openingStatus"));i++){var job=resumedWorker.claim();if(job!=null)resumedWorker.run(job);Thread.sleep(5);}
  assertEquals("GRANTED",view(opening).get("openingStatus"));assertEquals(originalBinding,application.opening(opening));
  UUID draw=jdbc.queryForObject("select draw_id from card_draw_result where opening_id=?",UUID.class,opening);
  assertTrue(resumedPolicy.verifyDraw(draw));assertEquals(binding,db.one("applicationRarityReplay",obj("draw",draw)).get("binding_id"));
  for(String field:List.of("openings","transfers","draws","grants","provider_submissions"))assertEquals(1L,((Number)db.one("diagnostics",obj("id",opening)).get(field)).longValue(),field);
 }
 @Test void competingBoundWorkersAndStaleRetriesKeepOneSubmissionDrawAndGrant()throws Exception {
  as(()->{ledger.scenario("GRANT_WRITE_FAILURE");return null;});
  UUID opening=as(()->ledger.create(request(UUID.randomUUID())).id());var originalBinding=new HashMap<>(application.opening(opening));
  var claimed=new ConcurrentLinkedQueue<Map<String,Object>>();ExecutorService workers=Executors.newFixedThreadPool(4);
  try{
   var start=new CountDownLatch(1);List<Future<?>> runs=new ArrayList<>();
   for(int n=0;n<4;n++)runs.add(workers.submit(()->{
    var competing=new OutboxWorker(db,provider,ledger,sandbox,false,0,1);start.await();
    for(int i=0;i<60;i++){
     var job=competing.claim();if(job!=null){assertEquals(opening,job.get("opening_id"));claimed.add(new HashMap<>(job));competing.run(job);}
     if("GRANTED".equals(jdbc.queryForObject("select status from opening where opening_id=?",String.class,opening)))break;
     Thread.sleep(5);
    }return null;
   }));
   start.countDown();for(var run:runs)run.get(45,TimeUnit.SECONDS);
   assertEquals("GRANTED",view(opening).get("openingStatus"));assertFalse(claimed.isEmpty());
   var grantClaims=claimed.stream().filter(j->"GRANT".equals(j.get("task_type"))).toList();assertTrue(grantClaims.size()>=2,"Injected grant failure must exercise a reclaimed retry");
   UUID draw=jdbc.queryForObject("select draw_id from card_draw_result where opening_id=?",UUID.class,opening);var frozenEvidence=new HashMap<>(db.one("applicationRarityReplay",obj("draw",draw)));
   List<Future<?>> staleRuns=new ArrayList<>();for(var job:claimed)staleRuns.add(workers.submit(()->{worker.run(new HashMap<>(job));worker.retry(job,0,"TEST_STALE_COMPLETED_LEASE");}));for(var run:staleRuns)run.get(30,TimeUnit.SECONDS);
   assertEquals("GRANTED",view(opening).get("openingStatus"));assertEquals(originalBinding,application.opening(opening));assertEquals(frozenEvidence,db.one("applicationRarityReplay",obj("draw",draw)));assertEquals(binding,frozenEvidence.get("binding_id"));assertTrue(application.verifyDraw(draw));
   assertEquals(0,jdbc.queryForObject("select count(*) from provider_outbox where opening_id=? and status<>'DONE'",Integer.class,opening));
   for(String field:List.of("openings","transfers","draws","grants","provider_submissions"))assertEquals(1L,((Number)db.one("diagnostics",obj("id",opening)).get(field)).longValue(),field);
  }finally{workers.shutdownNow();assertTrue(workers.awaitTermination(10,TimeUnit.SECONDS));}
 }

}
