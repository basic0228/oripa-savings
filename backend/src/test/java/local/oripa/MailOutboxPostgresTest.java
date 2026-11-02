package local.oripa;

import java.net.http.HttpRequest;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static local.oripa.Api.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.mail-worker-enabled=false","oripa.mail-delivery=RESEND","oripa.resend-api-key=re_isolated_test_key","oripa.mail-from=auth@oripa.example","oripa.mail-outbox-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="})
@Import(MailOutboxPostgresTest.Setup.class)
class MailOutboxPostgresTest {
  static class MutableClock extends Clock {
    Instant now=Instant.now();public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return this;}public Instant instant(){return now;}
    void advance(long seconds){now=now.plusSeconds(seconds);}
  }
  static class ProviderFixture implements ResendMailSender.Transport {
    final Map<String,UUID> accepted=new HashMap<>();final List<String> keys=new ArrayList<>();
    public synchronized ResendMailSender.Reply send(HttpRequest request){
      assertFalse(TransactionSynchronizationManager.isActualTransactionActive(),"Provider call must not hold database transaction locks");
      String key=request.headers().firstValue("Idempotency-Key").orElseThrow();keys.add(key);UUID id=accepted.computeIfAbsent(key,x->UUID.randomUUID());return new ResendMailSender.Reply(200,"{\"id\":\""+id+"\"}","");
    }
  }
  @TestConfiguration static class Setup {
    @Bean @Primary MutableClock outboxClock(){return new MutableClock();}
    @Bean ProviderFixture providerFixture(){return new ProviderFixture();}
    @Bean @Primary ResendMailSender testMailSender(MemberMailDelivery delivery,ObjectMapper json,MutableClock clock,ProviderFixture provider){return new ResendMailSender(delivery,json,clock,provider);}
  }
  @Autowired Db db;@Autowired JdbcTemplate sql;@Autowired MailOutbox outbox;@Autowired MemberMailService mail;
  @Autowired TestRestTemplate http;@Autowired ObjectMapper json;@Autowired DataSource source;@Autowired MutableClock clock;@Autowired ResendMailSender sender;@Autowired ProviderFixture provider;
  final List<UUID> users=new ArrayList<>();
  record Person(AuthClient client,String email,String password,UUID id){}

  @BeforeEach void guard()throws Exception{
    try(var connection=source.getConnection()){assertEquals("oripa_mock_test",connection.getCatalog());}
    clock.now=Instant.now();provider.accepted.clear();provider.keys.clear();
  }
  @AfterEach void cleanOwnJobs(){for(UUID user:users)sql.update("DELETE FROM member_mail_outbox WHERE user_id=?",user);users.clear();}
  Person person()throws Exception{
    var client=new AuthClient(http.getRootUri(),json);String email="outbox-it-"+UUID.randomUUID()+"@example.invalid",password=AuthClient.password();
    var reply=client.register(email,password,"발송검수");assertEquals(201,reply.status());UUID id=UUID.fromString(reply.data().get("id").toString());users.add(id);assertEquals(200,client.login(email,password).status());return new Person(client,email,password,id);
  }
  AuthClient anon()throws Exception{var client=new AuthClient(http.getRootUri(),json);client.fresh();return client;}
  Map<String,Object> row(UUID user){return sql.queryForMap("SELECT * FROM member_mail_outbox WHERE user_id=? ORDER BY created_at DESC LIMIT 1",user);}

  @Test void requestCommitsEncryptedIntentAndWorkerCompletesOneUseReset()throws Exception{
    Person a=person();var client=anon();var known=client.post("/auth/password-reset/request",obj("email",a.email()));var unknown=client.post("/auth/password-reset/request",obj("email",AuthClient.email()));
    assertEquals(200,known.status());assertEquals(known.data(),unknown.data());assertTrue(provider.keys.isEmpty());
    var stored=row(a.id());assertEquals("PENDING",stored.get("state"));assertFalse(new String((byte[])stored.get("encrypted_payload"),java.nio.charset.StandardCharsets.UTF_8).contains(a.email()));
    var job=outbox.claim();assertNotNull(job);assertEquals(a.email(),job.payload().to());String bearer=job.payload().link().split("token=")[1];
    assertFalse(json.writeValueAsString(known.json()).contains(bearer));var result=sender.send(job);assertTrue(result.sent());outbox.finish(job,result);
    assertEquals("SENT",row(a.id()).get("state"));assertNull(row(a.id()).get("encrypted_payload"));
    String next=AuthClient.password();assertEquals(200,client.post("/auth/password-reset/confirm",obj("token",bearer,"newPassword",next)).status());assertEquals(401,a.client().get("/me/accounts").status());assertEquals(200,a.client().login(a.email(),next).status());assertEquals(400,client.post("/auth/password-reset/confirm",obj("token",bearer,"newPassword",AuthClient.password())).status());
  }

  @Test void retryPreservesIntentAndLostResultUsesProviderIdempotency()throws Exception{
    Person a=person();mail.issue(a.id(),"RESET_PASSWORD");var first=outbox.claim();assertNotNull(first);var accepted=sender.send(first);assertTrue(accepted.sent());
    // Simulate process death after provider acceptance, before database completion.
    clock.advance(91);var recovered=outbox.claim();assertNotNull(recovered);assertEquals(first.id(),recovered.id());assertNotEquals(first.leaseId(),recovered.leaseId());assertEquals(first.payload(),recovered.payload());
    var replay=sender.send(recovered);assertEquals(accepted.messageId(),replay.messageId());assertEquals(1,provider.accepted.size());outbox.finish(recovered,replay);
    outbox.finish(first,ResendMailSender.Result.retry("STALE_WORKER",30));assertEquals("SENT",row(a.id()).get("state"));assertEquals(2,((Number)row(a.id()).get("attempt_count")).intValue());assertEquals(provider.keys.get(0),provider.keys.get(1));
  }

  @Test void rateLimitedProviderWaitsAndKeepsSameJob()throws Exception{
    Person a=person();mail.issue(a.id(),"RESET_PASSWORD");var first=outbox.claim();outbox.finish(first,ResendMailSender.Result.retry("PROVIDER_RATE_LIMIT",120));
    assertEquals("PENDING",row(a.id()).get("state"));assertNotNull(row(a.id()).get("encrypted_payload"));assertNull(outbox.claim());clock.advance(121);var retry=outbox.claim();assertEquals(first.id(),retry.id());outbox.finish(retry,sender.send(retry));assertNull(row(a.id()).get("encrypted_payload"));
  }

  @Test void supersededConsumedAndExpiredTokensAreNeverSubmitted()throws Exception{
    Person a=person();mail.issue(a.id(),"RESET_PASSWORD");UUID old=(UUID)row(a.id()).get("outbox_id");clock.advance(1);mail.issue(a.id(),"RESET_PASSWORD");var current=outbox.claim();assertNotNull(current);assertNotEquals(old,current.id());assertEquals("CANCELLED",sql.queryForObject("SELECT state FROM member_mail_outbox WHERE outbox_id=?",String.class,old));assertNull(sql.queryForObject("SELECT encrypted_payload FROM member_mail_outbox WHERE outbox_id=?",byte[].class,old));
    clock.advance(91);String token=current.payload().link().split("token=")[1];mail.reset(token,AuthClient.password());assertNull(outbox.claim());assertEquals("CANCELLED",row(a.id()).get("state"));assertTrue(provider.keys.isEmpty());
    Person b=person();mail.issue(b.id(),"VERIFY_EMAIL");clock.advance(86401);outbox.expire();assertNull(outbox.claim());assertNull(row(b.id()).get("encrypted_payload"));assertTrue(provider.keys.isEmpty());
  }

  @Test void concurrentWorkersClaimOnlyOneLease()throws Exception{
    Person a=person();mail.issue(a.id(),"VERIFY_EMAIL");ExecutorService pool=Executors.newFixedThreadPool(2);
    try{var one=pool.submit(()->outbox.claim());var two=pool.submit(()->outbox.claim());var jobs=Arrays.asList(one.get(15,TimeUnit.SECONDS),two.get(15,TimeUnit.SECONDS));assertEquals(1,jobs.stream().filter(Objects::nonNull).count());}finally{pool.shutdownNow();}
  }

  @Test void permanentRejectionAndCorruptPayloadAreErased()throws Exception{
    Person a=person();mail.issue(a.id(),"VERIFY_EMAIL");var job=outbox.claim();outbox.finish(job,ResendMailSender.Result.failed("PROVIDER_CONFIGURATION_REJECTED"));assertEquals("FAILED",row(a.id()).get("state"));assertNull(row(a.id()).get("encrypted_payload"));
    Person b=person();mail.issue(b.id(),"VERIFY_EMAIL");sql.update("UPDATE member_mail_outbox SET encrypted_payload=? WHERE user_id=?",new byte[32],b.id());assertNull(outbox.claim());assertEquals("PAYLOAD_UNREADABLE",row(b.id()).get("last_error_code"));assertNull(row(b.id()).get("encrypted_payload"));assertTrue(provider.keys.isEmpty());
  }

  @Test void sharedRequestLimitsSurviveNewServiceLimiterInstances(){
    String scope="outbox-limit-fixture:"+UUID.randomUUID();var first=new MemberMailService.Limits(clock,outbox,true);var second=new MemberMailService.Limits(clock,outbox,true);
    first.use(scope,3);second.use(scope,3);first.use(scope,3);assertEquals("TOO_MANY_ATTEMPTS",assertThrows(Api.Fault.class,()->second.use(scope,3)).code);clock.advance(901);second.use(scope,3);
  }

  @Test void postgresMicrosecondPrecisionDoesNotDelayNewJob()throws Exception{
    Person a=person();clock.now=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).plusNanos(123456789);mail.issue(a.id(),"VERIFY_EMAIL");assertNotNull(outbox.claim());
  }

  @Test void tokenAndIntentRollbackTogetherIfEnqueueFails()throws Exception{
    Person a=person();int before=sql.queryForObject("SELECT count(*) FROM member_mail_token WHERE user_id=?",Integer.class,a.id());
    assertThrows(RuntimeException.class,()->db.tx(()->{mail.issue(a.id(),"VERIFY_EMAIL");throw new IllegalStateException("synthetic rollback");}));
    assertEquals(before,sql.queryForObject("SELECT count(*) FROM member_mail_token WHERE user_id=?",Integer.class,a.id()));assertEquals(0,sql.queryForObject("SELECT count(*) FROM member_mail_outbox WHERE user_id=?",Integer.class,a.id()));assertTrue(provider.keys.isEmpty());
  }
}
