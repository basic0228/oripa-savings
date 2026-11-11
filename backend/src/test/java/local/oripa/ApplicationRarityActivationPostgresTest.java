package local.oripa;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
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
import static org.mockito.Mockito.*;
import static local.oripa.Api.*;

/** Full synthetic 58-pack/4,139-card rollout. Runs only in the official disposable MOCK database. */
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.poll-delay-ms=0","oripa.grant-retry-ms=1","oripa.inactive-rarity-drafts-enabled=true","oripa.application-rarity-enabled=true","spring.datasource.hikari.maximum-pool-size=8"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@org.junit.jupiter.api.extension.ExtendWith(OutboxIsolation.class)
@org.springframework.context.annotation.Import(RewardQuotaFixture.Configuration.class)
class ApplicationRarityActivationPostgresTest {
 @Autowired org.mybatis.spring.SqlSessionTemplate sql;@Autowired org.springframework.transaction.PlatformTransactionManager transactions;
 @Autowired JdbcTemplate jdbc;@Autowired Db db;@Autowired InactiveRarityPolicyService drafts;@Autowired ApplicationRarityPolicyService application;@Autowired LedgerService ledger;@Autowired OutboxWorker worker;@Autowired TestRestTemplate http;@Autowired ObjectMapper json;
 final UUID seed=UUID.fromString("20000000-0000-4000-8000-000000000001");
 java.nio.file.Path cliDir,cliManifest;
 UUID snapshot=UUID.randomUUID(),previousCatalog;ObjectNode scope;PackRarityMetadata metadata;ApplicationRarityActivationService service;ApplicationRarityActivationService.Manifest manifest;
 Map<String,List<String>> priorCore=new TreeMap<>();
 Map<UUID,Map<String,Object>> beforeUnaffectedDetails=new HashMap<>();List<Map<String,Object>> beforePointers,oldVersions,oldPools;Set<UUID> ownPacks=new HashSet<>(),targetPacks=new HashSet<>();Map<UUID,UUID> oldPolicies=new HashMap<>();
 record Member(UUID user,UUID source,UUID target){}
 @BeforeAll void fixture()throws Exception{
  cliDir=java.nio.file.Files.createTempDirectory("oripa-activation-cli-");cliManifest=cliDir.resolve("review.json");
  assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));previousCatalog=jdbc.queryForObject("select snapshot_id from catalog_current",UUID.class);
  for(String table:List.of("app_user","linked_account","user_consent","opening","transfer","card_draw_result","card_grant"))priorCore.put(table,jdbc.queryForList("select to_jsonb(r)::text from "+table+" r order by to_jsonb(r)::text",String.class));
  ObjectNode reference=(ObjectNode)PackRarityMetadata.INSTANCE.reference.deepCopy();reference.put("sourceSnapshotId",snapshot.toString());scope=(ObjectNode)ApplicationRarityActivationService.loadScope().deepCopy();scope.put("snapshotId",snapshot.toString());
  Map<String,JsonNode> audited=new HashMap<>();for(var a:InactiveRarityPolicyTest.audited())audited.put(a.get(0).asText(),a);
  Map<String,UUID> catalogs=new HashMap<>();for(var t:scope.path("targets"))catalogs.put(t.path("catalogPackId").asText(),UUID.randomUUID());
  for(var r:reference.path("packRules"))if(catalogs.containsKey(r.path("catalogPackId").asText()))((ObjectNode)r).put("catalogPackId",catalogs.get(r.path("catalogPackId").asText()).toString());
  metadata=new PackRarityMetadata(reference);scope.put("referenceHash",metadata.referenceHash);
  jdbc.update("insert into catalog_snapshot values (?,md5(?::text)||md5(?::text),'TRADING_CARD_MANAGER',?,now())",snapshot,snapshot.toString(),snapshot.toString(),previousCatalog);
  UUID series=UUID.randomUUID();jdbc.update("insert into catalog_series values (?,?,1,'Synthetic activation series','{}')",snapshot,series);
  Map<String,UUID> rarityIds=new HashMap<>();int packNo=0,cardNo=0;
  for(var target:scope.path("targets")){
   ObjectNode t=(ObjectNode)target;String originalCatalog=t.path("catalogPackId").asText();var audit=audited.get(originalCatalog);UUID cp=catalogs.get(originalCatalog),box=UUID.randomUUID(),pack=UUID.randomUUID(),version=UUID.randomUUID(),policy=UUID.randomUUID();int index=++packNo;
   t.put("catalogPackId",cp.toString());t.put("packId",pack.toString());t.put("oldVersionId",version.toString());ownPacks.add(pack);targetPacks.add(pack);oldPolicies.put(pack,policy);
   jdbc.update("insert into catalog_box values (?,?,?,?,?,'{}')",snapshot,box,index,series,"Synthetic activation box "+index);jdbc.update("insert into catalog_pack values (?,?,?,?,?,'{}')",snapshot,cp,index,box,"Synthetic activation pack "+index);
   createPack(pack,version,"ACT58-",index);
   String mode="CP2".equals(audit.get(1).asText())?"UNIFORM_CARD_WEIGHT_V1":"RARITY_GROUP_V1";
   jdbc.update("insert into reward_pack_version values (?,?,?,?)",version,snapshot,seed,mode);jdbc.update("insert into fixed_catalog_pack_version values (?,?,?)",version,snapshot,cp);
   List<Object[]> sources=new ArrayList<>(),inclusions=new ArrayList<>(),assets=new ArrayList<>(),cards=new ArrayList<>(),rewards=new ArrayList<>(),pools=new ArrayList<>(),candidates=new ArrayList<>();
   for(var row:InactiveRarityPolicyTest.cards(audit)){
    UUID sid=UUID.randomUUID(),card=UUID.randomUUID(),asset=UUID.randomUUID();String label=row.get("original_rarity").toString();UUID rarity=rarityIds.get(label);
    if(rarity==null){rarity=UUID.randomUUID();rarityIds.put(label,rarity);jdbc.update("insert into rarity values (?,?,?,?)",rarity,"A58-"+snapshot.toString().substring(0,8)+"-"+label,label,200+rarityIds.size());}
    int seq=++cardNo;sources.add(new Object[]{snapshot,sid,seq,row.get("name"),label,row.get("card_number"),json.writeValueAsString(obj("imageUrl",row.get("image_url")))});inclusions.add(new Object[]{snapshot,seq,sid,box});assets.add(new Object[]{asset,"a58:"+asset,row.get("image_url")});cards.add(new Object[]{card,"A58-"+card,row.get("name"),rarity,asset});rewards.add(new Object[]{card,asset,snapshot,sid,row.get("image_url"),label,row.get("card_number")});pools.add(new Object[]{version,card,row.get("name"),label,asset});
    String group="UNIFORM_CARD_WEIGHT_V1".equals(mode)?"UNIFORM":switch(label){case "C","U"->"BASIC";case "R","RR","RRR"->"RARE";case "SR","AR","CHR"->"SPECIAL";default->"TOP";};int mass=switch(group){case "BASIC"->70;case "RARE"->20;case "SPECIAL"->8;case "TOP"->2;default->1;};candidates.add(new Object[]{policy,version,card,group,mass});
   }
   jdbc.batchUpdate("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,name,language,original_rarity,card_number,payload) values (?,?,?,'SYNTHETIC_ACTIVATION_TEST',?,'KOR',?,?,?::jsonb)",sources);jdbc.batchUpdate("insert into catalog_inclusion values (?,?,?,?,'{}')",inclusions);jdbc.batchUpdate("insert into media_asset(asset_id,storage_key,mime_type,rights_status,rights_ref,virtual_reference,reference_url) values (?,?,'image/reference','PENDING','Synthetic disposable activation test',true,?)",assets);jdbc.batchUpdate("insert into card_catalog(card_id,card_code,name,rarity_id,asset_id,status) values (?,?,?,?,?,'ACTIVE')",cards);jdbc.batchUpdate("insert into reward_catalog_card(card_id,asset_id,snapshot_id,source_card_id,image_url,original_rarity,language,card_number) values (?,?,?,?,?,?,'KOR',?)",rewards);jdbc.batchUpdate("insert into pack_card_pool values (?,?,1,?,?,?)",pools);
   jdbc.update("insert into collection_probability_policy(policy_id,pack_version_id,snapshot_id,catalog_pack_id,mode) values (?,?,?,?,?)",policy,version,snapshot,cp,mode);jdbc.batchUpdate("insert into collection_probability_candidate values (?,?,?,?,?)",candidates);publish(pack,version);
  }
  assertEquals(4139,cardNo);
  // Sixty-three held-pack and three original-pack sentinels are outside the exact activation scope.
  for(int i=0;i<66;i++){UUID p=UUID.randomUUID(),v=UUID.randomUUID();ownPacks.add(p);createPack(p,v,i<63?"HELD63-":"ORIGINAL3-",100+i);jdbc.update("insert into pack_card_pool select ?,card_id,weight,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot from pack_card_pool where pack_version_id=?",v,seed);publish(p,v);}
  jdbc.update("update catalog_current set snapshot_id=?",snapshot);service=new ApplicationRarityActivationService(db,drafts,application,metadata,scope);service.validateScope();
  var legacy=new LedgerService(db,ledger.upgrades,ledger.originals,ledger.rewardQuota);for(var p:ledger.packs()){UUID id=(UUID)p.get("id");if(!targetPacks.contains(id)){var current=ledger.detail(id,(UUID)p.get("catalogPackId"));assertEquals(legacy.detail(id,(UUID)p.get("catalogPackId")),current,"Unbound detail must retain legacy contract");beforeUnaffectedDetails.put(id,current);}}assertTrue(beforeUnaffectedDetails.size()>=66);
  beforePointers=pointers();oldVersions=jdbc.queryForList("select v.* from pack_version v join fixed_catalog_pack_version f using(pack_version_id) where f.snapshot_id=? order by v.pack_version_id",snapshot);oldPools=jdbc.queryForList("select p.* from pack_card_pool p join fixed_catalog_pack_version f using(pack_version_id) where f.snapshot_id=? order by p.pack_version_id,p.card_id",snapshot);
 }
 void createPack(UUID p,UUID v,String prefix,int sort){jdbc.update("insert into pack(pack_id,pack_code,status,sort_order) values (?,?,'DRAFT',?)",p,prefix+p,900000+sort);jdbc.update("insert into pack_version(pack_version_id,pack_id,version_no,title,amount_krw,cover_asset_id,starts_at) select ?,?,1,'Synthetic activation fixture',amount_krw,cover_asset_id,now()-interval '1 minute' from pack_version where pack_version_id=?",v,p,seed);}
 void publish(UUID p,UUID v){jdbc.update("insert into pack_active_version values (?,?)",p,v);jdbc.update("update pack_version set published_at=now() where pack_version_id=?",v);jdbc.update("update pack set status='LIVE' where pack_id=?",p);}
 List<Map<String,Object>> pointers(){return jdbc.queryForList("select * from pack_active_version order by pack_id");}
 Map<String,Long> counts(){Map<String,Long> out=new TreeMap<>();for(String table:List.of("pack_version","pack_card_pool","fixed_catalog_pack_version","inactive_rarity_policy_snapshot","application_rarity_binding","application_rarity_activation","application_rarity_activation_item","app_user","linked_account","opening","transfer","card_draw_result","card_grant"))out.put(table,jdbc.queryForObject("select count(*) from "+table,Long.class));return out;}
 Db testDb(){return spy(new Db(sql,transactions));}
 ApplicationRarityActivationService with(Db other){return new ApplicationRarityActivationService(other,drafts,application,metadata,scope);}
 @AfterAll void restore()throws Exception{if(previousCatalog!=null)jdbc.update("update catalog_current set snapshot_id=?",previousCatalog);for(var p:ownPacks)jdbc.update("update pack set status='DRAFT' where pack_id=?",p);SecurityContextHolder.clearContext();if(cliManifest!=null)java.nio.file.Files.deleteIfExists(cliManifest);if(cliDir!=null)java.nio.file.Files.deleteIfExists(cliDir);}
 Map<String,Object> cli(ApplicationRarityActivationService target,String operation)throws Exception{return ApplicationRarityAdminCli.execute(ApplicationRarityAdminCli.parse(operation,"--manifest="+cliManifest,"--expected-hash="+manifest.hash()),ApplicationRarityAdminCli.gateway(target));}
 @Test @Order(0) void cliBootstrapHasNoWebWorkerMigrationOrAutomaticPolicyActivation(){
  var before=counts();var logging=org.springframework.boot.logging.LoggingSystem.get(getClass().getClassLoader());var level=logging.getLoggerConfiguration(org.springframework.boot.logging.LoggingSystem.ROOT_LOGGER_NAME).getConfiguredLevel();
  try(var context=ApplicationRarityAdminCli.application().run()){
   assertFalse(context instanceof org.springframework.boot.web.context.WebServerApplicationContext);assertTrue(context.getBeansOfType(OutboxWorker.class).isEmpty());assertTrue(context.getBeansOfType(org.flywaydb.core.Flyway.class).isEmpty());assertTrue(context.getBeansOfType(org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor.class).isEmpty());assertTrue(context.getBeansOfType(Application.class).isEmpty());
   var cliDb=context.getBean(Db.class);assertEquals("oripa_mock_test",cliDb.one("database",obj()).get("database"));assertFalse(context.getBean(ApplicationRarityPolicyService.class).enabled);assertFalse(context.getBean(InactiveRarityPolicyService.class).enabled);
   var readOnly=new ApplicationRarityActivationService(cliDb,context.getBean(InactiveRarityPolicyService.class),context.getBean(ApplicationRarityPolicyService.class),metadata,scope);assertEquals(service.dryRun(),readOnly.dryRun());
  }finally{logging.setLogLevel(null,level==null?org.springframework.boot.logging.LogLevel.INFO:level);}
  assertEquals(before,counts());assertEquals(beforePointers,pointers());
 }
 @Test @Order(1) void dryRunIsReadOnlyAndFreshnessChecksFailClosed()throws Exception{
  var before=counts();var dry=ApplicationRarityAdminCli.execute(ApplicationRarityAdminCli.parse("dry-run","--manifest="+cliManifest),ApplicationRarityAdminCli.gateway(service));assertEquals("REVIEW_REQUIRED",dry.get("state"));manifest=ApplicationRarityAdminCli.parse("apply","--manifest="+cliManifest,"--expected-hash="+dry.get("manifestHash")).manifest();assertEquals(manifest,service.dryRun());assertThrows(ApplicationRarityAdminCli.InputError.class,()->ApplicationRarityAdminCli.parse("apply","--manifest="+cliManifest,"--expected-hash="+"0".repeat(64)));assertEquals(before,counts());assertEquals(beforePointers,pointers());
  for(String key:List.of("referenceHash","snapshotId")){var changed=scope.deepCopy();changed.put(key,"stale");assertThrows(IllegalArgumentException.class,()->new ApplicationRarityActivationService(db,drafts,application,metadata,changed).dryRun());}
  for(String field:List.of("language","name","card_number","image_url")){
   Db altered=testDb();doAnswer(inv->{List<Map<String,Object>> rows=new ArrayList<>((List<Map<String,Object>>)inv.callRealMethod());rows.set(0,new HashMap<>(rows.get(0)));rows.get(0).put(field,"CHANGED");return rows;}).when(altered).list(eq("rarityActivationSource"),any());assertThrows(IllegalArgumentException.class,()->with(altered).apply(manifest));
  }
  for(String mutation:List.of("missing","additional")){Db altered=testDb();doAnswer(inv->{List<Map<String,Object>> rows=new ArrayList<>((List<Map<String,Object>>)inv.callRealMethod());if(mutation.equals("missing"))rows.remove(0);else rows.add(new HashMap<>(rows.get(0)));return rows;}).when(altered).list(eq("rarityActivationSource"),any());assertThrows(IllegalArgumentException.class,()->with(altered).apply(manifest));}
  for(String field:List.of("language","asset_id_snapshot","reference_asset_id")){Db altered=testDb();doAnswer(inv->{List<Map<String,Object>> rows=new ArrayList<>((List<Map<String,Object>>)inv.callRealMethod());rows.set(0,new HashMap<>(rows.get(0)));rows.get(0).put(field,field.equals("language")?"JPN":UUID.randomUUID());return rows;}).when(altered).list(eq("rarityActivationPool"),any());assertThrows(IllegalArgumentException.class,()->with(altered).apply(manifest));}
  Db staleCatalog=testDb();doAnswer(inv->{var r=new HashMap<>((Map<String,Object>)inv.callRealMethod());r.put("source_hash","0".repeat(64));return r;}).when(staleCatalog).one(eq("rarityActivationCatalogLock"),any());assertThrows(IllegalArgumentException.class,()->with(staleCatalog).apply(manifest));
  Db stale=testDb();doAnswer(inv->{var r=new HashMap<>((Map<String,Object>)inv.callRealMethod());r.put("pack_version_id",UUID.randomUUID());return r;}).when(stale).one(eq("rarityActivationCurrent"),any());assertThrows(IllegalArgumentException.class,()->with(stale).apply(manifest));
  jdbc.update("update catalog_current set snapshot_id=?",previousCatalog);try{assertThrows(IllegalArgumentException.class,()->service.apply(manifest));}finally{jdbc.update("update catalog_current set snapshot_id=?",snapshot);}
  assertEquals(before,counts());assertEquals(beforePointers,pointers());
 }
 @Test @Order(2) void failureHalfwayRollsBackEveryVersionPoolBindingPointerAndAudit(){
  assertNotNull(manifest);var before=counts();Db failing=testDb();AtomicInteger clones=new AtomicInteger();doAnswer(inv->{if(clones.incrementAndGet()==30)throw new IllegalStateException("SYNTHETIC_MID_BATCH_FAILURE");return inv.callRealMethod();}).when(failing).write(eq("rarityActivationCloneVersion"),any());
  assertEquals("SYNTHETIC_MID_BATCH_FAILURE",assertThrows(IllegalStateException.class,()->with(failing).apply(manifest)).getMessage());assertEquals(30,clones.get());assertEquals(before,counts());assertEquals(beforePointers,pointers());
 }
 static void await(CountDownLatch latch){try{assertTrue(latch.await(90,TimeUnit.SECONDS),"coordination timeout");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}}
 <T>T as(Member member,Supplier<T> work){var prior=SecurityContextHolder.getContext();try{var c=SecurityContextHolder.createEmptyContext();c.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new SecurityConfig.Member(member.user(),"activation@example.invalid","Activation fixture"),null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));SecurityContextHolder.setContext(c);return work.get();}finally{SecurityContextHolder.setContext(prior);}}
 Member member()throws Exception{var c=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();var r=c.register(email,password,"Activation fixture");assertEquals(201,r.status());assertEquals(200,c.login(email,password).status());var m=new Member(UUID.fromString(r.data().get("id").toString()),null,null);return as(m,()->{ledger.scenario("SUCCESS");var a=ledger.accounts();return new Member(m.user(),(UUID)a.stream().filter(x->"SOURCE".equals(x.get("role"))).findFirst().orElseThrow().get("id"),(UUID)a.stream().filter(x->"TARGET".equals(x.get("role"))&&"ELIGIBLE".equals(x.get("depositCapability"))).findFirst().orElseThrow().get("id"));});}
 Models.Create request(Member m,JsonNode target,boolean bound){UUID p=UUID.fromString(target.path("packId").asText());return new Models.Create(p,UUID.fromString(target.path(bound?"newVersionId":"oldVersionId").asText()),m.source(),m.target(),UUID.randomUUID(),UUID.fromString(target.path("catalogPackId").asText()),bound?UUID.fromString(target.path("bindingId").asText()):oldPolicies.get(p));}
 void settle(Member m,UUID opening)throws Exception{for(int i=0;i<100;i++){if("GRANTED".equals(as(m,()->ledger.view(opening)).get("openingStatus")))return;var job=worker.claim();if(job!=null)worker.run(job);Thread.sleep(5);}fail("opening did not settle");}
 UUID raceTransition(boolean rollback,Member first,Member late)throws Exception{
  var targets=ApplicationRarityActivationService.validate(manifest).path("targets");JsonNode a=targets.get(0),b=targets.get(1);var earlyRequest=request(first,a,rollback);var lateRequest=request(late,b,rollback);
  CountDownLatch readerLocked=new CountDownLatch(1),letCreate=new CountDownLatch(1),writerLocked=new CountDownLatch(1),letWriter=new CountDownLatch(1);Db observed=testDb();AtomicInteger locks=new AtomicInteger();
  doAnswer(inv->{Object result=inv.callRealMethod();if(locks.incrementAndGet()==58){writerLocked.countDown();await(letWriter);}return result;}).when(observed).one(eq("rarityActivationPackLock"),any());var transition=with(observed);ExecutorService threads=Executors.newFixedThreadPool(4);
  try{
   var accepted=threads.submit(()->db.tx(()->{db.one("lockPackForOpening",obj("pack",earlyRequest.packId()));readerLocked.countDown();await(letCreate);return as(first,()->ledger.create(earlyRequest).id());}));await(readerLocked);
   var change=threads.submit(()->cli(transition,rollback?"rollback":"apply"));Thread.sleep(100);assertFalse(change.isDone(),"transition must wait for pre-existing opening read lock");letCreate.countDown();UUID opening=accepted.get(90,TimeUnit.SECONDS);await(writerLocked);
   var staleCreate=threads.submit(()->as(late,()->assertThrows(Fault.class,()->ledger.create(lateRequest))));Thread.sleep(100);assertFalse(staleCreate.isDone(),"create must wait for transition pack locks");
   var identicalRetry=threads.submit(()->cli(service,rollback?"rollback":"apply"));
   Future<?> differentRetry=null;if(!rollback){var changed=(ObjectNode)ApplicationRarityActivationService.validate(manifest).deepCopy();changed.put("catalogHash","0".repeat(64));var different=ApplicationRarityActivationService.manifest(InactiveRarityPolicy.JSON.convertValue(changed,Object.class));differentRetry=threads.submit(()->assertThrows(IllegalArgumentException.class,()->service.apply(different)));}
   letWriter.countDown();String state=rollback?"ROLLED_BACK":"APPLIED";assertEquals(state,change.get(120,TimeUnit.SECONDS).get("state"));assertEquals(state,identicalRetry.get(120,TimeUnit.SECONDS).get("state"));assertEquals("PACK_VERSION_CHANGED",staleCreate.get(90,TimeUnit.SECONDS).code);if(differentRetry!=null)differentRetry.get(120,TimeUnit.SECONDS);
   assertEquals(0,jdbc.queryForObject("select count(*) from opening where user_id=?",Integer.class,late.user()));assertEquals(earlyRequest.packVersionId(),jdbc.queryForObject("select pack_version_id from opening where opening_id=?",UUID.class,opening));return opening;
  }finally{letCreate.countDown();letWriter.countDown();threads.shutdownNow();assertTrue(threads.awaitTermination(20,TimeUnit.SECONDS));}
 }
 void unchangedOldHistory(){
  for(var e:priorCore.entrySet())assertTrue(jdbc.queryForList("select to_jsonb(r)::text from "+e.getKey()+" r",String.class).containsAll(e.getValue()),"Pre-existing core rows changed: "+e.getKey());
  var all=jdbc.queryForList("select v.* from pack_version v join fixed_catalog_pack_version f using(pack_version_id) where f.snapshot_id=? and v.version_no=1 order by v.pack_version_id",snapshot);assertEquals(oldVersions,all);
  assertEquals(oldPools,jdbc.queryForList("select p.* from pack_card_pool p join fixed_catalog_pack_version f using(pack_version_id) join pack_version v using(pack_version_id) where f.snapshot_id=? and v.version_no=1 order by p.pack_version_id,p.card_id",snapshot));
  assertEquals(beforePointers.stream().filter(r->!targetPacks.contains(r.get("pack_id"))).toList(),pointers().stream().filter(r->!targetPacks.contains(r.get("pack_id"))).toList());assertUnaffectedDetails();
 }
 @Test @Order(3) void atomicExact58ApplyWithBothCreateRacesAndConcurrentIdenticalRetry()throws Exception{
  assertNotNull(manifest);Member first=member(),late=member();UUID oldOpening=raceTransition(false,first,late);
  assertEquals(58,jdbc.queryForObject("select count(*) from application_rarity_activation_item where activation_id=?",Integer.class,manifest.id()));assertEquals(1,jdbc.queryForObject("select count(*) from application_rarity_activation where activation_id=?",Integer.class,manifest.id()));
  assertEquals(4139,jdbc.queryForObject("select count(*) from pack_card_pool p join application_rarity_activation_item i on i.new_version_id=p.pack_version_id where i.activation_id=?",Integer.class,manifest.id()));unchangedOldHistory();
  for(var t:ApplicationRarityActivationService.validate(manifest).path("targets")){UUID p=UUID.fromString(t.path("packId").asText()),v=UUID.fromString(t.path("newVersionId").asText()),cp=UUID.fromString(t.path("catalogPackId").asText());assertEquals(v,jdbc.queryForObject("select pack_version_id from pack_active_version where pack_id=?",UUID.class,p));var detail=as(first,()->ledger.detail(p,cp));assertEquals(UUID.fromString(t.path("bindingId").asText()),detail.get("probabilityVersionId"));assertEquals(InactiveRarityPolicy.MODE,detail.get("probabilityPolicy"));assertFrozenDisclosure(detail,application.find(v,cp));var preview=(Map<String,Object>)as(first,()->ledger.preview(p,first.source(),first.target(),cp)).get("pack");assertEquals(detail.get("weights"),preview.get("weights"));}
  var forged=(ObjectNode)ApplicationRarityActivationService.validate(manifest).deepCopy();((ObjectNode)forged.path("targets").get(0)).put("poolHash","0".repeat(64));var other=ApplicationRarityActivationService.manifest(InactiveRarityPolicy.JSON.convertValue(forged,Object.class));assertThrows(IllegalArgumentException.class,()->service.apply(other));
  settle(first,oldOpening);assertNull(application.opening(oldOpening));for(String f:List.of("openings","transfers","draws","grants","provider_submissions"))assertEquals(1L,((Number)db.one("diagnostics",obj("id",oldOpening)).get(f)).longValue());
 }
 void assertUnaffectedDetails(){for(var entry:beforeUnaffectedDetails.entrySet()){var prior=entry.getValue();assertEquals(prior,ledger.detail(entry.getKey(),(UUID)prior.get("catalogPackId")),"Unbound and original detail/policy/weights must remain unchanged");}}
 void assertFrozenDisclosure(Map<String,Object> detail,Map<String,Object> binding){
  var frozen=InactiveRarityPolicy.validate(drafts.load((UUID)binding.get("source_policy_id")));var bound=InactiveRarityPolicy.parse(binding.get("canonical_snapshot").toString());
  Map<UUID,JsonNode> byCard=new HashMap<>();for(var c:bound.path("candidates"))byCard.put(UUID.fromString(c.path("cardId").asText()),c);
  Map<UUID,String> labels=new HashMap<>();for(var c:(List<Map<String,Object>>)detail.get("cards"))labels.put((UUID)c.get("id"),c.get("resolvedRarity").toString());
  var total=new java.math.BigInteger(frozen.path("totalWeight").asText());Map<String,java.math.BigInteger> expectedGroups=new TreeMap<>(),actualGroups=new TreeMap<>();
  for(var c:frozen.path("candidates"))expectedGroups.merge(c.path("rarity").asText(),new java.math.BigInteger(c.path("weight").asText()),java.math.BigInteger::add);
  java.math.BigInteger sum=java.math.BigInteger.ZERO;var weights=(List<Map<String,Object>>)detail.get("weights");assertEquals(byCard.size(),weights.size());
  for(var w:weights){UUID id=(UUID)w.get("cardId");var c=byCard.remove(id);assertNotNull(c);var numerator=((java.math.BigDecimal)w.get("numerator")).toBigIntegerExact();var denominator=((java.math.BigDecimal)w.get("denominator")).toBigIntegerExact();assertEquals(new java.math.BigInteger(c.path("weight").asText()),numerator);assertEquals(total,denominator);assertEquals(c.path("rarity").asText(),labels.get(id));assertEquals(0,((java.math.BigDecimal)w.get("probability")).compareTo(new java.math.BigDecimal(numerator).divide(new java.math.BigDecimal(total),java.math.MathContext.DECIMAL128)));sum=sum.add(numerator);actualGroups.merge(labels.get(id),numerator,java.math.BigInteger::add);}
  assertTrue(byCard.isEmpty());assertEquals(total,sum);assertEquals(expectedGroups,actualGroups);assertEquals(total,((java.math.BigDecimal)detail.get("weightTotal")).toBigIntegerExact());
  var taxonomy=(Map<String,Object>)detail.get("rarityTaxonomy");assertEquals(frozen.path("referenceHash").asText(),taxonomy.get("referenceHash"));assertFalse(detail.containsKey("rarityProbabilityPreview"));assertFalse(detail.containsKey("rarityPolicyDraft"));
 }
 @Test @Order(4) void rollbackRacesPreserveFrozenOpeningAndReplaySurvivesNewCatalogAndReference()throws Exception{
  assertNotNull(manifest);Member first=member(),late=member();UUID boundOpening=raceTransition(true,first,late);assertEquals(beforePointers,pointers());unchangedOldHistory();assertUnaffectedDetails();
  var binding=application.opening(boundOpening);assertNotNull(binding);assertTrue(((Number)service.drainStatus(manifest).get("nonterminal_openings")).longValue()>=1);assertTrue(((Number)service.drainStatus(manifest).get("global_nonterminal_openings")).longValue()>=1);
  jdbc.update("update catalog_current set snapshot_id=?",previousCatalog);
  var changed=metadata.reference.deepCopy();((ObjectNode)changed).put("notes","New reference after activation");var newer=new ApplicationRarityActivationService(db,drafts,application,new PackRarityMetadata(changed),scope);
  try{assertEquals("ROLLED_BACK",cli(newer,"apply").get("state"));assertEquals("ROLLED_BACK",cli(newer,"rollback").get("state"));settle(first,boundOpening);assertEquals(0L,((Number)cli(newer,"drain").get("nonterminal_openings")).longValue());assertEquals(0L,((Number)cli(newer,"drain").get("unfinished_outbox")).longValue());}finally{jdbc.update("update catalog_current set snapshot_id=?",snapshot);}
  UUID draw=jdbc.queryForObject("select draw_id from card_draw_result where opening_id=?",UUID.class,boundOpening);assertTrue(application.verifyDraw(draw));assertEquals(binding.get("binding_id"),db.one("applicationRarityReplay",obj("draw",draw)).get("binding_id"));
  for(String f:List.of("openings","transfers","draws","grants","provider_submissions"))assertEquals(1L,((Number)db.one("diagnostics",obj("id",boundOpening)).get(f)).longValue());
 }
}