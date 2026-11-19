package local.oripa;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import static local.oripa.Api.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.poll-delay-ms=0","oripa.grant-retry-ms=10"})
@Import(DailyRewardQuotaPostgresTest.Configuration.class)
@org.junit.jupiter.api.extension.ExtendWith(OutboxIsolation.class)
class DailyRewardQuotaPostgresTest {
  @TestConfiguration static class Configuration {@Bean @Primary TestQuota testQuota(Db db){return new TestQuota(db);}}
  static class TestQuota extends DailyRewardQuota {
    volatile Instant now=Instant.parse("2026-11-04T12:00:00Z");
    TestQuota(Db db){super(db);}
    @Override Usage inspect(UUID user){return at(user,now);}
  }
  @Autowired LedgerService ledger;@Autowired OutboxWorker worker;@Autowired Db db;@Autowired JdbcTemplate jdbc;
  @Autowired TestQuota quota;@Autowired AuthService auth;@Autowired TestRestTemplate http;
  @Autowired com.fasterxml.jackson.databind.ObjectMapper json;
  SecurityConfig.Member member;String email,password;UUID source,target,secondSource;List<Map<String,Object>> plans;
  <T>T as(Supplier<T> f){var old=SecurityContextHolder.getContext();try{var context=SecurityContextHolder.createEmptyContext();context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(member,null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));SecurityContextHolder.setContext(context);return f.get();}finally{SecurityContextHolder.setContext(old);}}
  @BeforeEach void setup(){
    assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));
    quota.now=Instant.parse("2026-11-04T12:00:00Z");email=AuthClient.email();password=AuthClient.password();auth.register(email,password,"일일한도검수");member=auth.authenticate(email,password);
    as(()->{var accounts=ledger.accounts();source=(UUID)accounts.stream().filter(a->"SOURCE".equals(a.get("role"))).findFirst().orElseThrow().get("id");target=(UUID)accounts.stream().filter(a->"TARGET".equals(a.get("role"))&&"ELIGIBLE".equals(a.get("depositCapability"))).findFirst().orElseThrow().get("id");ledger.scenario("SUCCESS");return null;});
    plans=ledger.packs().stream().limit(3).map(p->ledger.detail((UUID)p.get("id"))).toList();assertEquals(3,plans.size());
    secondSource=UUID.randomUUID();
    jdbc.update("insert into linked_account(account_id,user_id,account_role,bank_code,account_type,product_name,account_mask,provider_account_ref,owner_verified,deposit_capability,receive_eligibility,link_status) select ?,user_id,account_role,bank_code,account_type,product_name,account_mask,?,owner_verified,deposit_capability,receive_eligibility,'EXPIRED' from linked_account where account_id=?",secondSource,"mock:quota:"+secondSource,source);
    for(String type:List.of("ACCOUNT_LINK","TRANSFER"))jdbc.update("insert into user_consent(consent_id,user_id,consent_type,account_id,document_version,status,agreed_at,expires_at) values(?,?,?,?,'quota-fixture','ACTIVE',now(),now()+interval '1 day')",UUID.randomUUID(),member.id(),type,secondSource);
  }
  Models.Create request(int index,UUID account){var p=plans.get(index);return new Models.Create((UUID)p.get("id"),(UUID)p.get("versionId"),account,target,UUID.randomUUID(),(UUID)p.get("catalogPackId"),(UUID)p.get("probabilityVersionId"));}
  void selectSource(UUID account){db.tx(()->{jdbc.update("update linked_account set link_status='EXPIRED' where user_id=? and account_role='WITHDRAWAL' and link_status='ACTIVE'",member.id());jdbc.update("update linked_account set link_status='ACTIVE' where user_id=? and account_id=?",member.id(),account);return null;});}
  UUID create(Models.Create request){selectSource(request.sourceAccountId());return as(()->ledger.create(request).id());}
  UUID success(int index){UUID id=create(request(index,index%2==0?source:secondSource));settle(id);assertEquals("GRANTED",as(()->ledger.view(id)).get("openingStatus"));return id;}
  void drain(int steps){for(int i=0;i<steps;i++){var job=worker.claim();if(job!=null)worker.run(job);}}
  void settle(UUID id){for(int i=0;i<25;i++){if(Set.of("GRANTED","REVEALED","FAILED","UNKNOWN","REVERSED").contains(as(()->ledger.view(id)).get("openingStatus")))return;drain(1);}}
  long openings(){return jdbc.queryForObject("select count(*) from opening where user_id=?",Long.class,member.id());}
  void fillFrom(int used){for(int i=used;i<DailyRewardQuota.LIMIT;i++)success(i%3);}
  void full(){selectSource(source);var fault=as(()->assertThrows(Fault.class,()->ledger.create(request(0,source))));assertEquals(DailyRewardQuota.CODE,fault.code);assertEquals(422,fault.status);}
  @Test void tenAcrossPacksAndAccountsBlockNextBeforeAnyTransferAndReplayStillWorks(){
    var first=request(0,source);UUID id=create(first);settle(id);fillFrom(1);assertEquals(DailyRewardQuota.LIMIT,quota.inspect(member.id()).used());
    full();assertEquals(DailyRewardQuota.LIMIT,openings());assertEquals(DailyRewardQuota.LIMIT,jdbc.queryForObject("select count(*) from transfer t join opening o using(opening_id) where o.user_id=?",Integer.class,member.id()));
    assertFalse(as(()->ledger.create(first)).fresh());assertEquals(id,create(first));assertEquals(DailyRewardQuota.LIMIT,openings());
    var p=plans.get(0);var preview=as(()->ledger.preview((UUID)p.get("id"),source,target,(UUID)p.get("catalogPackId")));assertEquals(false,preview.get("allowed"));assertEquals(DailyRewardQuota.CODE,preview.get("reasonCode"));assertEquals(0L,((Map<?,?>)preview.get("dailyRewardQuota")).get("remaining"));
    var changed=new Models.Create(first.packId(),first.packVersionId(),secondSource,target,first.clientRequestId(),first.catalogPackId(),first.probabilityVersionId());assertEquals("IDEMPOTENCY_CONFLICT",as(()->assertThrows(Fault.class,()->ledger.create(changed))).code);
  }
  @Test void concurrentDifferentRequestsCannotReserveMoreThanLastSlot()throws Exception{
    for(int i=0;i<DailyRewardQuota.LIMIT-1;i++)success(i%3);selectSource(secondSource);var pool=Executors.newFixedThreadPool(8);
    try{var jobs=new ArrayList<Future<UUID>>();for(int i=0;i<8;i++)jobs.add(pool.submit(()->as(()->{try{return ledger.create(request(2,secondSource)).id();}catch(Fault f){assertEquals("OPENING_IN_PROGRESS",f.code);return null;}})));var accepted=new ArrayList<UUID>();for(var job:jobs){UUID id=job.get(20,TimeUnit.SECONDS);if(id!=null)accepted.add(id);}assertEquals(1,accepted.size());assertEquals(DailyRewardQuota.LIMIT,openings());settle(accepted.get(0));full();}finally{pool.shutdownNow();}
  }
  @Test void finalFailureAndReturnBeforeGrantReleaseReservations(){
    as(()->{ledger.scenario("INSUFFICIENT_FUNDS");return null;});UUID failed=create(request(0,source));settle(failed);assertEquals(0,quota.inspect(member.id()).used());
    as(()->{ledger.scenario("SUCCESS");return null;});UUID returned=create(request(0,source));
    for(int i=0;i<20&&!"TRANSFER_SUCCEEDED".equals(as(()->ledger.view(returned)).get("openingStatus"));i++)drain(1);
    assertEquals(1,quota.inspect(member.id()).used());as(()->{worker.fixture(returned,"RETURNED");return null;});drain(2);assertEquals(0,quota.inspect(member.id()).used());
    success(0);fillFrom(1);full();assertEquals(DailyRewardQuota.LIMIT+2,openings());
  }
  @Test void revokingAlreadyGrantedCardDoesNotRefillDailyQuota(){
    UUID id=success(0);fillFrom(1);as(()->{worker.fixture(id,"RETURNED");return null;});assertEquals("REVOKED",db.one("grant",obj("id",id)).get("status"));assertEquals(DailyRewardQuota.LIMIT,quota.inspect(member.id()).used());full();
  }
  @Test void kstMidnightResetsByImmutableStartDateAndDoesNotDuplicateYesterdayReplay(){
    quota.now=Instant.parse("2026-11-04T14:59:59.999Z");var first=request(0,source);UUID id=create(first);settle(id);fillFrom(1);full();
    assertEquals("2026-11-04",quota.inspect(member.id()).day().toString());assertEquals(Instant.parse("2026-11-04T15:00:00Z"),quota.inspect(member.id()).resetsAt());
    quota.now=Instant.parse("2026-11-04T15:00:00Z");assertEquals(0,quota.inspect(member.id()).used());assertEquals(id,create(first));assertEquals(0,quota.inspect(member.id()).used());success(0);assertEquals(1,quota.inspect(member.id()).used());assertEquals(DailyRewardQuota.LIMIT+1,openings());
    assertEquals(DailyRewardQuota.LIMIT,quota.at(member.id(),Instant.parse("2026-11-04T14:59:59Z")).used());
  }
  @Test void pendingResultRemainsBlockedAcrossMidnightAndGrantRetryKeepsReservation()throws Exception{
    quota.now=Instant.parse("2026-11-04T14:59:59Z");as(()->{ledger.scenario("UNKNOWN");return null;});UUID unknown=create(request(0,source));settle(unknown);quota.now=Instant.parse("2026-11-04T15:00:00Z");assertEquals(0,quota.inspect(member.id()).used());assertEquals("OPENING_IN_PROGRESS",as(()->assertThrows(Fault.class,()->ledger.create(request(0,source)))).code);
    as(()->{worker.fixture(unknown,"SUCCESS");ledger.scenario("GRANT_WRITE_FAILURE");return null;});drain(3);UUID delayed=create(request(0,source));drain(3);assertNotNull(db.one("draw",obj("id",delayed)));assertNull(db.one("grant",obj("id",delayed)));assertEquals(1,quota.inspect(member.id()).used());Thread.sleep(30);drain(8);assertNotNull(db.one("grant",obj("id",delayed)));assertEquals(1,quota.inspect(member.id()).used());
  }
  @Test void httpMemberLimitIsPrivateAndDoesNotAffectAnotherMember()throws Exception{
    String email=AuthClient.email(),password=AuthClient.password();AuthClient client=new AuthClient(http.getRootUri(),json);assertEquals(201,client.register(email,password,"다른회원").status());assertEquals(200,client.login(email,password).status());var other=auth.authenticate(email,password);success(0);fillFrom(1);full();assertEquals(0,quota.inspect(other.id()).used());
    assertEquals(401,http.getForEntity("/api/v1/me/accounts",Map.class).getStatusCode().value());
    AuthClient own=new AuthClient(http.getRootUri(),json);assertEquals(200,own.login(this.email,this.password).status());var result=own.post("/openings",request(0,source).json());assertEquals(422,result.status());assertEquals(DailyRewardQuota.CODE,result.code());assertEquals(DailyRewardQuota.LIMIT,openings());
  }
}
