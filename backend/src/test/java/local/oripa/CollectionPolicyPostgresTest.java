package local.oripa;
import java.util.*;import java.util.concurrent.*;import java.util.function.Supplier;
import org.junit.jupiter.api.*;import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;import org.springframework.beans.factory.annotation.Autowired;import org.springframework.boot.test.context.SpringBootTest;import org.springframework.boot.test.web.client.TestRestTemplate;import org.springframework.jdbc.core.JdbcTemplate;import com.fasterxml.jackson.databind.ObjectMapper;import org.springframework.security.core.context.SecurityContextHolder;import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;import org.springframework.security.core.authority.SimpleGrantedAuthority;
import static local.oripa.Api.*;import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.poll-delay-ms=0","oripa.collector-qa-enabled=true","oripa.owned-test-transfer-enabled=true"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS) @org.junit.jupiter.api.extension.ExtendWith(OutboxIsolation.class)
@org.springframework.context.annotation.Import(RewardQuotaFixture.Configuration.class)
class CollectionPolicyPostgresTest {
 @Autowired RewardQuotaFixture quotaFixture;
 @Autowired LedgerService ledger;@Autowired CollectionUpgradeService upgrades;@Autowired OutboxWorker worker;@Autowired Db db;@Autowired JdbcTemplate jdbc;@Autowired TestRestTemplate http;@Autowired ObjectMapper json;
 UUID sid=UUID.randomUUID(),weighted=UUID.randomUUID(),fallback=UUID.randomUUID(),single=UUID.randomUUID(),pack=UUID.fromString("30000000-0000-4000-8000-000000000001"),version,uniformVersion,user,source,target,card;List<Map<String,Object>> previous;AuthClient client;String email,password;
 <T>T as(UUID member,Supplier<T> f){var old=SecurityContextHolder.getContext();try{var ctx=SecurityContextHolder.createEmptyContext();ctx.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new SecurityConfig.Member(member,"fixture@example.invalid","Fixture"),null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));SecurityContextHolder.setContext(ctx);return f.get();}finally{SecurityContextHolder.setContext(old);}}
 @BeforeAll void catalog(){assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));previous=jdbc.queryForList("select * from pack_active_version");UUID series=UUID.randomUUID();jdbc.update("insert into catalog_snapshot values (?,md5(?::text)||md5(?::text),'TRADING_CARD_MANAGER',null,now())",sid,sid.toString(),sid.toString());jdbc.update("insert into catalog_series values (?,?,1,'Policy fixture','{}')",sid,series);
  List<UUID> boxes=new ArrayList<>(),cards=new ArrayList<>();int n=0;for(UUID cp:List.of(weighted,fallback,single)){UUID box=UUID.randomUUID();boxes.add(box);int i=++n;jdbc.update("insert into catalog_box values (?,?,?,?,?,'{}')",sid,box,i,series,"Policy box "+i);jdbc.update("insert into catalog_pack values (?,?,?,?,?,'{}')",sid,cp,i,box,"Policy pack "+i);}
  String[] rarities={"C","U","R","SR","SAR",null};for(int i=0;i<rarities.length;i++){UUID c=UUID.randomUUID();cards.add(c);jdbc.update("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,name,language,original_rarity,card_number,payload) values (?,?,?,'SYNTHETIC',?,'KOR',?,?,'{}')",sid,c,i+1,"Policy card "+i,rarities[i],"POL-"+i);}
  int seq=0;for(int i=0;i<5;i++)jdbc.update("insert into catalog_inclusion values (?,?,?,?,'{}')",sid,++seq,cards.get(i),boxes.get(0));for(int i:new int[]{0,5})jdbc.update("insert into catalog_inclusion values (?,?,?,?,'{}')",sid,++seq,cards.get(i),boxes.get(1));jdbc.update("insert into catalog_inclusion values (?,?,?,?,'{}')",sid,++seq,cards.get(0),boxes.get(2));
  assertEquals(3,jdbc.queryForObject("select prepare_catalog_rewards(?)",Integer.class,sid));uniformVersion=jdbc.queryForObject("select pack_version_id from pack_active_version where pack_id=?",UUID.class,pack);assertEquals(3,jdbc.queryForObject("select activate_collection_policy(?)",Integer.class,sid));version=jdbc.queryForObject("select pack_version_id from pack_active_version where pack_id=?",UUID.class,pack);card=jdbc.queryForObject("select card_id from reward_catalog_card where snapshot_id=? and source_card_id=?",UUID.class,sid,cards.get(0));
 }
 @AfterAll void restore(){if(previous!=null)for(var r:previous)jdbc.update("update pack_active_version set pack_version_id=? where pack_id=?",r.get("pack_version_id"),r.get("pack_id"));SecurityContextHolder.clearContext();}
 @BeforeEach void member()throws Exception{client=new AuthClient(http.getRootUri(),json);email=AuthClient.email();password=AuthClient.password();var r=client.register(email,password,"정책검수");assertEquals(201,r.status());user=UUID.fromString(r.data().get("id").toString());assertEquals(200,client.login(email,password).status());as(user,()->{ledger.scenario("SUCCESS");var a=ledger.accounts();source=UUID.fromString(a.stream().filter(x->"SOURCE".equals(x.get("role"))).findFirst().orElseThrow().get("id").toString());target=UUID.fromString(a.stream().filter(x->"TARGET".equals(x.get("role"))&&"ELIGIBLE".equals(x.get("depositCapability"))).findFirst().orElseThrow().get("id").toString());return null;});}
 void earn(int count){as(user,()->{for(int i=0;i<count;i++){quotaFixture.nextHistoryDayIfFull(user);UUID oid=ledger.create(new Models.Create(pack,version,source,target,UUID.randomUUID(),single,policy(single))).id();for(int j=0;j<12&&!"GRANTED".equals(ledger.view(oid).get("openingStatus"));j++){var job=worker.claim();if(job!=null)worker.run(job);}assertEquals("GRANTED",ledger.view(oid).get("openingStatus"));assertNotNull(jdbc.queryForObject("select draw_id from collection_draw_policy_evidence where draw_id=(select draw_id from card_draw_result where opening_id=?)",UUID.class,oid));}return null;});}
 UUID policy(UUID cp){return jdbc.queryForObject("select policy_id from collection_probability_policy where pack_version_id=? and catalog_pack_id=?",UUID.class,version,cp);}
 Map<String,Object> state(){return as(user,()->upgrades.preview(card));}
 @Test void frozenPackPoliciesExposeExactProbabilitiesAndRejectStaleVersion(){as(user,()->{var p=ledger.detail(pack,weighted);assertEquals("RARITY_GROUP_V1",p.get("probabilityPolicy"));assertNotNull(p.get("probabilityVersionId"));Map<String,Double> masses=new HashMap<>();for(Object r:(List<?>)p.get("weights")){var w=(Map<String,Object>)r;masses.merge(str(w,"group"),((Number)w.get("probability")).doubleValue(),Double::sum);}assertEquals(Map.of("BASIC",.7,"RARE",.2,"SPECIAL",.08,"TOP",.02),masses);var f=ledger.detail(pack,fallback);assertEquals("UNIFORM_CARD_WEIGHT_V1",f.get("probabilityPolicy"));for(Object r:(List<?>)f.get("weights"))assertEquals(.5,((Number)((Map<?,?>)r).get("probability")).doubleValue());assertEquals("PACK_VERSION_CHANGED",assertThrows(Fault.class,()->ledger.create(new Models.Create(pack,uniformVersion,source,target,UUID.randomUUID(),single))).code);return null;});assertEquals(3,jdbc.queryForObject("select activate_collection_policy(?)",Integer.class,sid));assertEquals(version,jdbc.queryForObject("select pack_version_id from pack_active_version where pack_id=?",UUID.class,pack));assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update collection_probability_candidate set group_mass=1 where pack_version_id=?",version));}
 @Test void nineCardsUpgradeThreeThenFiveAndUndoInOrderWithoutRewritingGrants()throws Exception{earn(9);List<Map<String,Object>> preserved=jdbc.queryForList("select to_jsonb(g)::text as row from card_grant g where user_id=? order by grant_id",user);UUID key=UUID.randomUUID();var pool=Executors.newFixedThreadPool(10);List<Map<String,Object>> results=new ArrayList<>();try{var futures=new ArrayList<Future<Map<String,Object>>>();for(int i=0;i<10;i++)futures.add(pool.submit(()->as(user,()->upgrades.upgrade(card,key,1))));for(var f:futures)results.add(f.get(30,TimeUnit.SECONDS));}finally{pool.shutdownNow();}assertTrue(results.stream().allMatch(results.get(0)::equals));assertEquals(6,((Number)state().get("availableQuantity")).intValue());assertEquals(1,((Number)state().get("level")).intValue());assertEquals("IDEMPOTENCY_CONFLICT",as(user,()->assertThrows(Fault.class,()->upgrades.upgrade(card,key,2))).code);
  var second=as(user,()->upgrades.upgrade(card,UUID.randomUUID(),2));assertEquals(1,((Number)state().get("availableQuantity")).intValue());assertEquals(2,((Number)state().get("level")).intValue());UUID first=UUID.fromString(results.get(0).get("id").toString()),last=UUID.fromString(second.get("id").toString());assertEquals("UPGRADE_UNDO_CONFLICT",as(user,()->assertThrows(Fault.class,()->upgrades.undo(card,first,UUID.randomUUID()))).code);
  UUID undoKey=UUID.randomUUID();var undone=as(user,()->upgrades.undo(card,last,undoKey));assertEquals(undone,as(user,()->upgrades.undo(card,last,undoKey)));assertEquals(6,((Number)state().get("availableQuantity")).intValue());as(user,()->upgrades.undo(card,first,UUID.randomUUID()));assertEquals(9,((Number)state().get("availableQuantity")).intValue());assertEquals(0,((Number)state().get("level")).intValue());as(user,()->upgrades.upgrade(card,UUID.randomUUID(),1));assertEquals(preserved,jdbc.queryForList("select to_jsonb(g)::text as row from card_grant g where user_id=? order by grant_id",user));assertEquals(9,jdbc.queryForObject("select count(*) from opening where user_id=?",Integer.class,user));assertEquals(6,((Number)as(user,()->ledger.collection(null,null)).get(0).get("count")).intValue());assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("delete from collection_material where user_id=?",user));}
 @Test void materialReversalSuspendsEffectAndUndoReturnsOnlyActiveMaterials(){earn(9);var first=as(user,()->upgrades.upgrade(card,UUID.randomUUID(),1));var second=as(user,()->upgrades.upgrade(card,UUID.randomUUID(),2));UUID oid=jdbc.queryForObject("select g.opening_id from collection_material m join card_grant g using(grant_id) where m.action_id=? limit 1",UUID.class,UUID.fromString(first.get("id").toString()));as(user,()->{worker.fixture(oid,"RETURNED");return null;});assertEquals(true,state().get("suspended"));assertEquals(0,((Number)state().get("level")).intValue());as(user,()->upgrades.undo(card,UUID.fromString(second.get("id").toString()),UUID.randomUUID()));assertEquals(true,state().get("suspended"));as(user,()->upgrades.undo(card,UUID.fromString(first.get("id").toString()),UUID.randomUUID()));assertEquals(8,((Number)state().get("availableQuantity")).intValue());assertEquals(false,state().get("suspended"));}
 @Test void baseReversalSuspendsAndOtherMemberCannotSpendAndHttpRequiresCsrf()throws Exception{earn(4);String path="/me/collection/cards/"+card;assertEquals(403,client.call(path+"/upgrade",obj("clientRequestId",UUID.randomUUID(),"targetLevel",1),false).status());assertEquals(400,client.post(path+"/upgrade",obj("clientRequestId",UUID.randomUUID(),"targetLevel",1,"userId",user)).status());AuthClient stranger=new AuthClient(http.getRootUri(),json);String e=AuthClient.email(),p=AuthClient.password();stranger.register(e,p,"다른회원");stranger.login(e,p);assertEquals(404,stranger.get(path+"/upgrade-preview").status());assertEquals(404,stranger.post(path+"/upgrade",obj("clientRequestId",UUID.randomUUID(),"targetLevel",1)).status());var response=client.post(path+"/upgrade",obj("clientRequestId",UUID.randomUUID(),"targetLevel",1));assertEquals(200,response.status());UUID event=UUID.fromString(response.data().get("id").toString());assertEquals(409,stranger.post(path+"/upgrades/"+event+"/undo",obj("clientRequestId",UUID.randomUUID())).status());UUID baseOpening=jdbc.queryForObject("select g.opening_id from collection_action a join card_grant g on g.grant_id=a.base_grant_id where a.action_id=?",UUID.class,event);as(user,()->{worker.fixture(baseOpening,"RETURNED");return null;});assertEquals(true,state().get("suspended"));assertEquals(0,((Number)state().get("level")).intValue());}
 @Test void unavailableSelectedPoolIsRejectedBeforeAnyOpeningOrTransfer(){jdbc.update("update card_catalog set status='INACTIVE' where card_id=?",card);try{assertEquals("PACK_UNAVAILABLE",as(user,()->assertThrows(Fault.class,()->ledger.create(new Models.Create(pack,version,source,target,UUID.randomUUID(),single,policy(single))))).code);assertEquals(0,jdbc.queryForObject("select count(*) from opening where user_id=?",Integer.class,user));}finally{jdbc.update("update card_catalog set status='ACTIVE' where card_id=?",card);}}
 @Test void oldClientsAndOldWorkersCannotCreateUniformResultsForNewPolicies(){
  assertEquals("PACK_VERSION_CHANGED",as(user,()->assertThrows(Fault.class,()->ledger.create(new Models.Create(pack,version,source,target,UUID.randomUUID(),single)))).code);
  UUID raw=UUID.randomUUID();assertThrows(RuntimeException.class,()->db.tx(()->{db.write("newOpening",obj("id",raw,"user",user,"version",version,"source",source,"target",target,"sourceDisplay","Fixture source","targetDisplay","Fixture target","amount",1000,"key",UUID.randomUUID(),"hash",new byte[32],"providerKey","mock:"+raw,"scenario","SUCCESS","catalogSnapshot",sid,"catalogPack",single));db.write("newTransfer",obj("transferId",UUID.randomUUID(),"id",raw,"providerKey","mock:"+raw));return null;}));assertEquals(0,jdbc.queryForObject("select count(*) from opening where opening_id=?",Integer.class,raw));
  as(user,()->{UUID oid=ledger.create(new Models.Create(pack,version,source,target,UUID.randomUUID(),single,policy(single))).id();for(int i=0;i<8&&!"TRANSFER_SUCCEEDED".equals(ledger.view(oid).get("openingStatus"));i++){var job=worker.claim();if(job!=null)worker.run(job);}assertEquals("TRANSFER_SUCCEEDED",ledger.view(oid).get("openingStatus"));UUID asset=jdbc.queryForObject("select asset_id from reward_catalog_card where card_id=?",UUID.class,card);assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("insert into card_draw_result(draw_id,opening_id,user_id,pack_version_id,card_id,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot,algorithm_version) values(?,?,?,?,?,'fixture','C',?,'secure-random-weighted-v1')",UUID.randomUUID(),oid,user,version,card,asset));assertEquals(0,jdbc.queryForObject("select count(*) from card_draw_result where opening_id=?",Integer.class,oid));var job=worker.claim();assertNotNull(job);worker.run(job);assertEquals("GRANTED",ledger.view(oid).get("openingStatus"));assertEquals(policy(single),((Map<?,?>)((Map<?,?>)ledger.view(oid).get("opening")).get("request")).get("probabilityVersionId"));return null;});
 }
 @Test void insufficientAndConcurrentDifferentRequestsCannotDoubleSpend()throws Exception{earn(4);var pool=Executors.newFixedThreadPool(2);try{var futures=new ArrayList<Future<String>>();for(int i=0;i<2;i++)futures.add(pool.submit(()->as(user,()->{try{upgrades.upgrade(card,UUID.randomUUID(),1);return "OK";}catch(Fault e){return e.code;}})));var values=new ArrayList<String>();for(var f:futures)values.add(f.get(30,TimeUnit.SECONDS));assertEquals(1,values.stream().filter("OK"::equals).count());assertEquals(1,((Number)state().get("availableQuantity")).intValue());assertEquals("INSUFFICIENT_DUPLICATES",as(user,()->assertThrows(Fault.class,()->upgrades.upgrade(card,UUID.randomUUID(),2))).code);}finally{pool.shutdownNow();}}


 // Stage real opening/transfer/draw and insert an immutable scored QA receipt once.
 // The separate bound-rarity test covers automatic scoring from actual frozen evidence.
 void earnRankedFixture(int score,java.time.Instant... receiptTimes){
  as(user,()->{
   ledger.scenario("GRANT_WRITE_FAILURE");
   for(var receiptTime:receiptTimes){
    var opening=ledger.create(new Models.Create(pack,version,source,target,UUID.randomUUID(),single,policy(single))).id();
    for(int attempt=0;attempt<12&&db.one("draw",obj("id",opening))==null;attempt++){
     var job=worker.claim();if(job!=null)worker.run(job);
    }
    assertEquals("TRANSFER_SUCCEEDED",ledger.view(opening).get("openingStatus"));
    db.tx(()->{
     assertEquals(1,jdbc.update("INSERT INTO card_grant(grant_id,opening_id,user_id,card_id,draw_id,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot,pack_version_id,collector_points,granted_at) SELECT ?,opening_id,user_id,card_id,draw_id,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot,pack_version_id,?,CAST(? AS timestamptz) FROM card_draw_result WHERE opening_id=?",UUID.randomUUID(),score,receiptTime.toString(),opening));
     db.write("openingState",obj("id",opening,"status","GRANTED"));
     db.write("resolveCases",obj("id",opening));
     return null;
    });
    assertEquals("GRANTED",ledger.view(opening).get("openingStatus"));
   }
   return null;
  });
 }
 @Test void collectorVisibilityIsOptInAndDailyReceiptTotalsSurviveUpgradeUndoAndRetries()throws Exception{
  final String profile="/me/collector-profile", today="/collectors/today";
  assertEquals(401,new AuthClient(http.getRootUri(),json).get(today).status());
  assertEquals(obj("available",true,"participating",false),client.get(profile).data().entrySet().stream().filter(e->e.getValue()!=null).collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,Map.Entry::getValue)));
  assertEquals(400,client.post(profile,obj("participating",true,"nickname","private@example.invalid")).status());
  assertEquals(403,client.call(profile,obj("participating",true,"nickname","Fixture One"),false).status());

  var kst=java.time.ZoneId.of("Asia/Seoul");
  var day=java.time.LocalDate.now(kst);
  var start=day.atStartOfDay(kst).toInstant();
  var previous=day.minusDays(1).atStartOfDay(kst).toInstant();
  earnRankedFixture(2,start.minusNanos(1000),start,start.plusNanos(1000),start.plusNanos(2000));
  UUID firstUser=user; AuthClient first=client;
  assertEquals(List.of(),first.get(today).data().get("items"));
  assertEquals(200,first.post(profile,obj("participating",true,"nickname","Fixture One")).status());
  member(); earnRankedFixture(2,start,start.plusNanos(1000),start.plusNanos(2000));
  AuthClient second=client;
  assertEquals(409,second.post(profile,obj("participating",true,"nickname","fixture one")).status());
  assertEquals(200,second.post(profile,obj("participating",true,"nickname","Fixture Two")).status());
  member(); earnRankedFixture(5,start);
  AuthClient third=client;
  assertEquals(200,third.post(profile,obj("participating",true,"nickname","Fixture Three")).status());
  var expected=List.of(obj("rank",1,"nickname","Fixture One","points",6),obj("rank",1,"nickname","Fixture Two","points",6),obj("rank",3,"nickname","Fixture Three","points",5));
  assertEquals(expected,third.get(today).data().get("items"));
  var yesterday=db.list("visibleQaCollectorRanks",obj("start",previous.toString(),"end",start.toString(),"limit",10));
  assertEquals(1,yesterday.size());
  assertEquals("Fixture One",yesterday.get(0).get("public_nickname"));
  assertEquals(2,((Number)yesterday.get(0).get("score")).intValue());
  assertEquals(400,third.get(today+"?cursor=bad").status());

  var before=jdbc.queryForList("SELECT grant_id,granted_at,collector_points FROM card_grant WHERE user_id=? ORDER BY grant_id",firstUser);
  UUID upgradeKey=UUID.randomUUID(),undoKey=UUID.randomUUID();
  String path="/me/collection/cards/"+card;
  var action=first.post(path+"/upgrade",obj("clientRequestId",upgradeKey,"targetLevel",1));
  assertEquals(200,action.status());
  assertEquals(action.data(),first.post(path+"/upgrade",obj("clientRequestId",upgradeKey,"targetLevel",1)).data());
  var undo=first.post(path+"/upgrades/"+action.data().get("id")+"/undo",obj("clientRequestId",undoKey));
  assertEquals(200,undo.status());
  assertEquals(undo.data(),first.post(path+"/upgrades/"+action.data().get("id")+"/undo",obj("clientRequestId",undoKey)).data());
  assertEquals(before,jdbc.queryForList("SELECT grant_id,granted_at,collector_points FROM card_grant WHERE user_id=? ORDER BY grant_id",firstUser));
  assertEquals(expected,third.get(today).data().get("items"));
  assertEquals(200,first.post(profile,obj("participating",false)).status());
  assertEquals(List.of(obj("rank",1,"nickname","Fixture Two","points",6),obj("rank",2,"nickname","Fixture Three","points",5)),third.get(today).data().get("items"));
 }

 @Test void preRegisteredSyntheticRolesUseExistingOwnerOnlyReadPaths()throws Exception{
  UUID expectedSource=source,expectedTarget=target;
  AuthClient original=client;
  jdbc.update("INSERT INTO qa_transfer_account(account_id) VALUES (?),(?)",expectedSource,expectedTarget);
  assertEquals(401,new AuthClient(http.getRootUri(),json).get("/me/savings-preparation").status());
  var preparation=original.get("/me/savings-preparation");
  assertEquals(200,preparation.status());
  var rows=(List<Map<String,Object>>)preparation.data().get("accounts");
  var qa=original.get("/me/qa-transfer");
  assertEquals(true,qa.data().get("available"));
  assertEquals(Set.of(expectedSource.toString(),expectedTarget.toString()),new HashSet<>((List<String>)qa.data().get("accountIds")));
  assertTrue(rows.stream().anyMatch(row->expectedSource.toString().equals(row.get("id"))&&"SOURCE".equals(row.get("role"))));
  assertTrue(rows.stream().anyMatch(row->expectedTarget.toString().equals(row.get("id"))&&"TARGET".equals(row.get("role"))&&"ELIGIBLE".equals(row.get("depositCapability"))));
  member();
  var stranger=client.get("/me/savings-preparation");
  assertFalse(stranger.data().toString().contains(expectedSource.toString()));
  assertFalse(stranger.data().toString().contains(expectedTarget.toString()));
  assertEquals(List.of(),client.get("/me/qa-transfer").data().get("accountIds"));
 }

 @Test void twoOwnedEnrolledAccountsUseTheSuccessfulIsolatedPathOnly()throws Exception{
  final String endpoint="/me/qa-transfer/opening";
  UUID requestId=UUID.randomUUID();
  var input=obj("packId",pack,"packVersionId",version,"sourceAccountId",source,"targetAccountId",target,
      "clientRequestId",requestId,"catalogPackId",single,"probabilityVersionId",policy(single));
  assertEquals(401,new AuthClient(http.getRootUri(),json).get("/me/qa-transfer").status());
  assertEquals(403,client.call(endpoint,input,false).status());
  assertEquals(422,client.post(endpoint,input).status());
  jdbc.update("INSERT INTO qa_transfer_account(account_id) VALUES (?)",source);
  assertEquals(422,client.post(endpoint,input).status());
  jdbc.update("DELETE FROM qa_transfer_account WHERE account_id=?",source);
  jdbc.update("INSERT INTO qa_transfer_account(account_id) VALUES (?)",target);
  assertEquals(422,client.post(endpoint,input).status());
  jdbc.update("INSERT INTO qa_transfer_account(account_id) VALUES (?)",source);
  UUID owner=user;AuthClient first=client;
  var same=new HashMap<>(input);same.put("targetAccountId",source);
  assertEquals(422,first.post(endpoint,same).status());
  member();assertEquals(422,client.post(endpoint,input).status());
  assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM opening WHERE user_id IN (?,?)",Integer.class,owner,user));
  as(owner,()->{ledger.scenario("RECIPIENT_REJECTED");return null;});
  var created=first.post(endpoint,input);assertEquals(202,created.status());
  final String summary="/me/savings-summary";
  assertEquals(401,new AuthClient(http.getRootUri(),json).get(summary).status());
  assertEquals(0,((Number)first.get(summary).data().get("monthlyKrw")).intValue());
  var repeated=first.post(endpoint,input);assertEquals(200,repeated.status());
  assertEquals(created.data().get("opening"),repeated.data().get("opening"));
  var opening=(Map<?,?>)created.data().get("opening");
  UUID oid=UUID.fromString(opening.get("id").toString());
  as(owner,()->{for(int j=0;j<12&&!"GRANTED".equals(ledger.view(oid).get("openingStatus"));j++){var job=worker.claim();if(job!=null)worker.run(job);}return null;});
  assertEquals("GRANTED",as(owner,()->ledger.view(oid)).get("openingStatus"));
  var saved=first.get(summary).data();
  long amount=((Number)opening.get("amountKrw")).longValue();
  assertEquals("READY",saved.get("state"));
  assertEquals(amount,((Number)saved.get("monthlyKrw")).longValue());
  assertEquals(amount,((Number)saved.get("totalKrw")).longValue());
  String past=java.time.YearMonth.now(java.time.ZoneId.of("Asia/Seoul")).minusMonths(1).toString();
  assertEquals(0,((Number)first.get(summary+"?month="+past).data().get("monthlyKrw")).intValue());
  assertEquals(0,((Number)client.get(summary).data().get("totalKrw")).intValue());
  String boundary="2026-11-30T15:00:00Z";
  String[] november=Models.monthBounds("2026-11"),december=Models.monthBounds("2026-12");
  String inMonth="SELECT CAST(? AS timestamptz)>=CAST(? AS timestamptz) AND CAST(? AS timestamptz)<CAST(? AS timestamptz)";
  assertTrue(jdbc.queryForObject(inMonth,Boolean.class,"2026-11-30T14:59:59Z",november[0],"2026-11-30T14:59:59Z",november[1]));
  assertFalse(jdbc.queryForObject(inMonth,Boolean.class,boundary,november[0],boundary,november[1]));
  assertTrue(jdbc.queryForObject(inMonth,Boolean.class,boundary,december[0],boundary,december[1]));
  assertEquals(200,first.post("/openings/"+oid+"/revealed",Map.of()).status());
  assertEquals(200,first.post("/openings/"+oid+"/revealed",Map.of()).status());
  assertEquals("SUCCEEDED",jdbc.queryForObject("SELECT status FROM transfer WHERE opening_id=?",String.class,oid));
  assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM sandbox_bank_transfer WHERE opening_id=?",Integer.class,oid));
  assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM qa_transfer_receipt WHERE opening_id=? AND withdrawal_confirmed_at IS NOT NULL AND deposit_confirmed_at IS NOT NULL",Integer.class,oid));
 }

 @Autowired AuthController authController;
 @Test void signupCollectorChoiceIsExplicitPrivateAndAtomic() throws Exception {
  authController.attempts.clear("register:127.0.0.1");
  var candidate=new AuthClient(http.getRootUri(),json);
  String email=AuthClient.email(),pass=AuthClient.password(),name="Signup"+UUID.randomUUID().toString().substring(0,8);
  candidate.fresh();
  assertEquals(400,candidate.post("/auth/register",obj("email",email,"password",pass,"nickname",name,"collectorParticipation","true")).status());
  assertEquals(400,candidate.post("/auth/register",obj("email",email,"password",pass,"nickname","Too.Long.For.Public.Name","collectorParticipation",true)).status());
  assertNull(db.one("memberByEmail",obj("email",email)));
  assertEquals(201,candidate.post("/auth/register",obj("email",email,"password",pass,"nickname",name,"collectorParticipation",true)).status());
  assertEquals(401,candidate.get("/collectors/today").status());
  assertEquals(200,candidate.login(email,pass).status());
  assertEquals(name,candidate.get("/me/collector-profile").data().get("nickname"));
  assertFalse(candidate.get("/collectors/today").data().get("items").toString().contains(name));
  var other=new AuthClient(http.getRootUri(),json); other.fresh();
  String otherEmail=AuthClient.email();
  var conflict=other.post("/auth/register",obj("email",otherEmail,"password",pass,"nickname",name.toUpperCase(Locale.ROOT),"collectorParticipation",true));
  assertEquals(409,conflict.status());
  assertEquals("COLLECTOR_NICKNAME_TAKEN",((Map<?,?>)conflict.json().get("error")).get("code"));
  assertNull(db.one("memberByEmail",obj("email",otherEmail)));
  assertEquals(201,other.post("/auth/register",obj("email",otherEmail,"password",pass,"nickname",name,"collectorParticipation",false)).status());
  assertEquals(200,other.login(otherEmail,pass).status());
  assertEquals(false,other.get("/me/collector-profile").data().get("participating"));
  assertEquals(false,client.get("/me/collector-profile").data().get("participating"));
  var privateOnly=new AuthClient(http.getRootUri(),json);privateOnly.fresh();String privateEmail=AuthClient.email();
  assertEquals(201,privateOnly.post("/auth/register",obj("email",privateEmail,"password",pass,"nickname","1234","collectorParticipation",false)).status());
  assertEquals(200,privateOnly.login(privateEmail,pass).status());
  assertEquals(false,privateOnly.get("/me/collector-profile").data().get("participating"));
  assertEquals(200,candidate.post("/me/collector-profile",obj("participating",false)).status());
  assertEquals(false,candidate.get("/me/collector-profile").data().get("participating"));
  assertEquals(200,candidate.post("/me/collector-profile",obj("participating",true,"nickname",name+"A")).status());
 }
}
