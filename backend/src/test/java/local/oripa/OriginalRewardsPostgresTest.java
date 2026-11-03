package local.oripa;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import com.fasterxml.jackson.databind.ObjectMapper;
import static local.oripa.Api.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.poll-delay-ms=0","oripa.grant-retry-ms=10"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(OutboxIsolation.class)
@org.springframework.context.annotation.Import(RewardQuotaFixture.Configuration.class)
class OriginalRewardsPostgresTest {
 @Autowired RewardQuotaFixture quotaFixture;
 @Autowired LedgerService ledger;@Autowired OutboxWorker worker;@Autowired Db db;@Autowired JdbcTemplate jdbc;@Autowired TestRestTemplate http;@Autowired ObjectMapper json;
 UUID user,source,target;AuthClient client;String email,password;List<Map<String,Object>> plans;Map<UUID,String> priorStatus=new HashMap<>();
 <T>T as(UUID member,Supplier<T> f){var old=SecurityContextHolder.getContext();try{var ctx=SecurityContextHolder.createEmptyContext();ctx.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new SecurityConfig.Member(member,"fixture@example.invalid","Fixture"),null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));SecurityContextHolder.setContext(ctx);return f.get();}finally{SecurityContextHolder.setContext(old);}}
 @BeforeAll void activate(){assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));plans=jdbc.queryForList("select p.pack_id,p.status,v.* from original_reward_version v join pack_version pv using(pack_version_id) join pack p using(pack_id) order by series_id,pv.amount_krw");assertEquals(9,plans.size());for(var p:plans){priorStatus.put((UUID)p.get("pack_id"),(String)p.get("status"));jdbc.update("update pack set status='LIVE' where pack_id=?",p.get("pack_id"));}}
 @AfterAll void restore(){for(var e:priorStatus.entrySet())jdbc.update("update pack set status=? where pack_id=?",e.getValue(),e.getKey());SecurityContextHolder.clearContext();}
 @BeforeEach void member()throws Exception{client=new AuthClient(http.getRootUri(),json);email=AuthClient.email();password=AuthClient.password();var response=client.register(email,password,"원본지급검수");assertEquals(201,response.status());user=UUID.fromString(response.data().get("id").toString());assertEquals(200,client.login(email,password).status());as(user,()->{ledger.scenario("SUCCESS");var accounts=ledger.accounts();source=(UUID)accounts.stream().filter(a->"SOURCE".equals(a.get("role"))).findFirst().orElseThrow().get("id");target=(UUID)accounts.stream().filter(a->"TARGET".equals(a.get("role"))&&"ELIGIBLE".equals(a.get("depositCapability"))).findFirst().orElseThrow().get("id");return null;});}
 Models.Create request(int plan,UUID key){var p=plans.get(plan);return new Models.Create((UUID)p.get("pack_id"),(UUID)p.get("pack_version_id"),source,target,key,null,(UUID)p.get("probability_version_id"));}
 UUID create(int plan){quotaFixture.nextHistoryDayIfFull(user);return as(user,()->ledger.create(request(plan,UUID.randomUUID())).id());}
 Map<String,Object> view(UUID id){return as(user,()->ledger.view(id));}
 Map<String,Object> grant(UUID id){return (Map<String,Object>)view(id).get("grant");}
 void drain(int n){for(int i=0;i<n;i++){var job=worker.claim();if(job!=null)worker.run(job);}}
 void settle(UUID id){for(int i=0;i<20&&!Set.of("GRANTED","REVEALED","FAILED","UNKNOWN").contains(str(view(id),"openingStatus"));i++)drain(1);}
 @Test void allNinePlansHaveFiftyFrozenTwoPercentCardsAndSharedIds()throws Exception{
  Set<Object> all=new HashSet<>();for(int i=0;i<9;i++){var p=plans.get(i);var detail=ledger.detail((UUID)p.get("pack_id"));assertEquals("ORIGINAL_UNIFORM_50_V1",detail.get("probabilityPolicy"));assertEquals(p.get("probability_version_id"),detail.get("probabilityVersionId"));assertEquals(50,((List<?>)detail.get("cards")).size());assertTrue(str(detail,"imageUrl").matches("/assets/originals/rewards/v1/[a-f0-9]{64}\\.png"));for(Object raw:(List<?>)detail.get("weights")){var w=(Map<?,?>)raw;assertEquals(.02,((Number)w.get("probability")).doubleValue());}for(Object raw:(List<?>)detail.get("cards")){var c=(Map<?,?>)raw;assertNotNull(c.get("originalArt"));assertNull(c.get("sourceCardId"));all.add(c.get("id"));}assertEquals(200,client.get("/packs/"+p.get("pack_id")).status());}assertEquals(150,all.size());
  var good=request(0,UUID.randomUUID());assertEquals("PACK_VERSION_CHANGED",as(user,()->assertThrows(Fault.class,()->ledger.create(new Models.Create(good.packId(),good.packVersionId(),source,target,good.clientRequestId())))).code);assertEquals(0,jdbc.queryForObject("select count(*) from opening where user_id=?",Integer.class,user));
 }
 @Test void concurrentRequestsRevealReloadAndOtherMemberAccessPreserveOneGrant()throws Exception{
  var r=request(0,UUID.randomUUID());var pool=Executors.newFixedThreadPool(8);Set<UUID> ids=new HashSet<>();try{var jobs=new ArrayList<Future<UUID>>();for(int i=0;i<8;i++)jobs.add(pool.submit(()->as(user,()->ledger.create(r).id())));for(var job:jobs)ids.add(job.get(30,TimeUnit.SECONDS));}finally{pool.shutdownNow();}assertEquals(1,ids.size());UUID id=ids.iterator().next();settle(id);var fixed=grant(id);assertNotNull(fixed);var art=((Map<?,?>)fixed.get("card")).get("originalArt");assertNotNull(art);
  as(user,()->{ledger.reveal(id);ledger.reveal(id);assertFalse(ledger.create(r).fresh());return null;});assertEquals(fixed,grant(id));assertEquals(200,client.get("/openings/"+id).status());client.post("/auth/logout",Map.of());assertEquals(200,client.login(email,password).status());assertEquals(fixed.get("id").toString(),((Map<?,?>)client.get("/openings/"+id).data().get("grant")).get("id"));
  var stranger=new AuthClient(http.getRootUri(),json);String e=AuthClient.email(),p=AuthClient.password();stranger.register(e,p,"다른회원");stranger.login(e,p);assertEquals(404,stranger.get("/openings/"+id).status());assertEquals(404,stranger.post("/openings/"+id+"/revealed",Map.of()).status());assertEquals(403,client.call("/openings",obj("packId",r.packId(),"packVersionId",r.packVersionId(),"sourceAccountId",source,"targetAccountId",target,"clientRequestId",UUID.randomUUID(),"probabilityVersionId",r.probabilityVersionId()),false).status());
  var counts=db.one("diagnostics",obj("id",id));for(String k:List.of("openings","transfers","draws","grants","provider_submissions"))assertEquals(1L,((Number)counts.get(k)).longValue(),k);assertEquals("IDEMPOTENCY_CONFLICT",as(user,()->assertThrows(Fault.class,()->ledger.create(request(1,r.clientRequestId())))).code);
 }
 @Test void delayedGrantRetainsDrawAndReturnsRevokeOnlyItsReward()throws Exception{
  as(user,()->{ledger.scenario("GRANT_WRITE_FAILURE");return null;});UUID id=create(3);drain(3);var draw=db.one("draw",obj("id",id));assertNotNull(draw);assertNull(grant(id));Thread.sleep(25);drain(8);assertEquals("GRANTED",view(id).get("openingStatus"));assertEquals(draw.get("draw_id"),db.one("draw",obj("id",id)).get("draw_id"));var fixed=grant(id).get("card");as(user,()->{worker.fixture(id,"RETURNED");return null;});assertEquals("REVOKED",grant(id).get("status"));assertEquals(fixed,grant(id).get("card"));assertTrue(as(user,()->ledger.collection(null,null)).isEmpty());assertEquals("REVERSED",view(id).get("openingStatus"));
 }
 @Test void everySeriesAndAmountActuallyGrantsOneMatchingCard(){
  for(int i=0;i<9;i++){UUID id=create(i);settle(id);assertEquals("GRANTED",view(id).get("openingStatus"));var c=(Map<?,?>)grant(id).get("card");var art=(Map<?,?>)c.get("originalArt");assertEquals(1,jdbc.queryForObject("select count(*) from pack_card_pool where pack_version_id=? and card_id=?",Integer.class,plans.get(i).get("pack_version_id"),c.get("id")));assertTrue(art.get("scene").toString().startsWith("/assets/originals/rewards/v1/"));assertEquals(1L,((Number)db.one("diagnostics",obj("id",id)).get("active_grants")).longValue());}
 }
 @Test void successWithoutDestinationReceiptAndForeignCardAreRejected(){
  as(user,()->{ledger.scenario("UNKNOWN");return null;});UUID id=create(0);settle(id);worker.apply(id,new FinanceProvider.Result("mock:receipt-test","SUCCEEDED",null,"missing-receipt:"+id,null));assertEquals("UNKNOWN",view(id).get("openingStatus"));assertNull(grant(id));assertNull(db.one("draw",obj("id",id)));
  as(user,()->{worker.fixture(id,"SUCCESS");return null;});var foreign=jdbc.queryForMap("select * from pack_card_pool where pack_version_id=? limit 1",plans.get(3).get("pack_version_id"));assertThrows(org.springframework.dao.DataAccessException.class,()->db.write("drawInsert",obj("drawId",UUID.randomUUID(),"id",id,"user",user,"version",plans.get(0).get("pack_version_id"),"card",foreign.get("card_id"),"asset",foreign.get("asset_id_snapshot"),"algorithm","secure-random-original-v1")));drain(8);assertNotNull(grant(id));
 }
 @Test void failureUnknownDebitOnlyAndMissingReceiptNeverGrant(){
  for(String scenario:List.of("INSUFFICIENT_FUNDS","UNKNOWN","DEBIT_ONLY")){as(user,()->{ledger.scenario(scenario);return null;});UUID id=create(6);settle(id);assertNull(grant(id));assertNull(db.one("draw",obj("id",id)));if(!scenario.equals("INSUFFICIENT_FUNDS")){assertEquals("OPENING_IN_PROGRESS",as(user,()->assertThrows(Fault.class,()->ledger.create(request(6,UUID.randomUUID())))).code);as(user,()->{worker.fixture(id,"SUCCESS");return null;});drain(8);assertNotNull(grant(id));as(user,()->{worker.fixture(id,"RETURNED");return null;});}}
 }
 @Test void unavailableArtAndSnapshotMutationFailBeforeAnyTransfer(){
  UUID card=jdbc.queryForObject("select card_id from pack_card_pool where pack_version_id=? limit 1",UUID.class,plans.get(0).get("pack_version_id"));jdbc.update("update card_catalog set status='INACTIVE' where card_id=?",card);try{assertEquals("PACK_UNAVAILABLE",as(user,()->assertThrows(Fault.class,()->ledger.create(request(0,UUID.randomUUID())))).code);assertEquals(0,jdbc.queryForObject("select count(*) from opening where user_id=?",Integer.class,user));}finally{jdbc.update("update card_catalog set status='ACTIVE' where card_id=?",card);}
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update original_reward_card set render_json='{}' where card_id=?",card));assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update original_reward_version set policy='ORIGINAL_UNIFORM_50_V1' where pack_version_id=?",plans.get(0).get("pack_version_id")));assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update pack_card_pool set weight=2 where pack_version_id=?",plans.get(0).get("pack_version_id")));
 }
 @Test void duplicateCardsAcrossAmountsAccumulateAndReversalRemovesExactlyOne(){
  Object card=null;List<UUID> openings=new ArrayList<>();for(int i=0;i<2;i++){UUID id=create(i);openings.add(id);drain(2);assertEquals("TRANSFER_SUCCEEDED",view(id).get("openingStatus"));var c=jdbc.queryForMap("select * from pack_card_pool where pack_version_id=? order by card_id limit 1",plans.get(i).get("pack_version_id"));if(card!=null)assertEquals(card,c.get("card_id"));card=c.get("card_id");db.write("drawInsert",obj("drawId",UUID.randomUUID(),"id",id,"user",user,"version",plans.get(i).get("pack_version_id"),"card",card,"asset",c.get("asset_id_snapshot"),"algorithm","secure-random-original-v1"));drain(4);assertNotNull(grant(id));}
  var collection=as(user,()->ledger.collection(null,null));assertEquals(1,collection.size());assertEquals(2,((Number)collection.get(0).get("count")).intValue());assertEquals(false,((Map<?,?>)collection.get(0).get("upgrade")).get("supported"));as(user,()->{worker.fixture(openings.get(0),"RETURNED");return null;});assertEquals(1,((Number)as(user,()->ledger.collection(null,null)).get(0).get("count")).intValue());assertEquals("ACTIVE",grant(openings.get(1)).get("status"));
 }
}
