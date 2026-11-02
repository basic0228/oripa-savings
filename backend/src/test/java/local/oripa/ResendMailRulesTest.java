package local.oripa;

import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.Flow;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class ResendMailRulesTest {
  static MockEnvironment environment(){return new MockEnvironment().withProperty("oripa.mail-delivery","RESEND").withProperty("oripa.resend-api-key","re_isolated_test_key").withProperty("oripa.mail-from","auth@oripa.example").withProperty("oripa.mail-outbox-key",Base64.getEncoder().encodeToString(new byte[32])).withProperty("spring.datasource.url","jdbc:postgresql://127.0.0.1:55437/oripa_mock_test");}
  static MailOutbox.Lease job(){Instant now=Instant.now();return new MailOutbox.Lease(UUID.randomUUID(),UUID.randomUUID(),"RESET_PASSWORD",new MailOutbox.Payload("auth@oripa.example","RESET_PASSWORD","fixture@example.invalid","http://127.0.0.1:5176/#/reset-password?token="+"A".repeat(43)),now.plusSeconds(1800),1,now);}

  @Test void externalConfigurationRequiresKeySenderAndSeparatePayloadKey(){
    for(var env:List.of(environment().withProperty("oripa.resend-api-key",""),environment().withProperty("oripa.mail-from","onboarding@resend.dev"),environment().withProperty("oripa.mail-from","a@oripa.example\r\nBcc: victim@example.invalid"))){assertThrows(IllegalStateException.class,()->new MemberMailDelivery(env,new RuntimePolicy(env)));}
    var env=environment().withProperty("oripa.mail-outbox-key","bad");var delivery=new MemberMailDelivery(env,new RuntimePolicy(env));assertThrows(IllegalStateException.class,()->new MailOutboxCipher(env,delivery));
  }
  @Test void encryptionUsesFreshNonceAndAuthenticatesJobAndPurpose(){
    var env=environment();var cipher=new MailOutboxCipher(env,new MemberMailDelivery(env,new RuntimePolicy(env)));UUID id=UUID.randomUUID();byte[] plain="fixture@example.invalid bearer-secret".getBytes(StandardCharsets.UTF_8);
    byte[] a=cipher.encrypt(id,"VERIFY_EMAIL",plain),b=cipher.encrypt(id,"VERIFY_EMAIL",plain);assertFalse(Arrays.equals(a,b));assertArrayEquals(plain,cipher.decrypt(id,"VERIFY_EMAIL",a));assertFalse(new String(a,StandardCharsets.UTF_8).contains("bearer-secret"));
    assertThrows(IllegalStateException.class,()->cipher.decrypt(UUID.randomUUID(),"VERIFY_EMAIL",a));assertThrows(IllegalStateException.class,()->cipher.decrypt(id,"RESET_PASSWORD",a));a[a.length-1]^=1;assertThrows(IllegalStateException.class,()->cipher.decrypt(id,"VERIFY_EMAIL",a));
  }
  @Test void senderUsesFixedHttpsEndpointImmutablePayloadAndSameIdempotencyKey()throws Exception{
    var env=environment();var delivery=new MemberMailDelivery(env,new RuntimePolicy(env));List<HttpRequest> seen=new ArrayList<>();UUID provider=UUID.randomUUID();
    var sender=new ResendMailSender(delivery,new ObjectMapper(),Clock.systemUTC(),request->{seen.add(request);return new ResendMailSender.Reply(200,"{\"id\":\""+provider+"\"}","");});
    var job=job();assertTrue(sender.send(job).sent());assertEquals(provider,sender.send(job).messageId());assertEquals(2,seen.size());
    assertEquals("https://api.resend.com/emails",seen.get(0).uri().toString());assertEquals("POST",seen.get(0).method());assertEquals("oripa-member-mail/"+job.id(),seen.get(0).headers().firstValue("Idempotency-Key").orElseThrow());assertEquals(seen.get(0).headers(),seen.get(1).headers());assertArrayEquals(body(seen.get(0)),body(seen.get(1)));assertTrue(new String(body(seen.get(0)),StandardCharsets.UTF_8).contains("reset-password"));assertFalse(job.toString().contains("fixture@"));
  }
  @Test void temporaryAndPermanentResponsesDoNotExposeProviderBody(){
    var env=environment();var delivery=new MemberMailDelivery(env,new RuntimePolicy(env));
    for(int status:List.of(401,403,422,429,500,503,302)){
      var sender=new ResendMailSender(delivery,new ObjectMapper(),Clock.systemUTC(),request->new ResendMailSender.Reply(status,"SENSITIVE_PROVIDER_BODY fixture@example.invalid","120"));var result=sender.send(job());assertFalse(result.sent());assertEquals(status==429||status>=500,result.retryable());assertFalse(result.toString().contains("SENSITIVE"));if(status==429)assertEquals(120,result.retryAfterSeconds());
    }
    var broken=new ResendMailSender(delivery,new ObjectMapper(),Clock.systemUTC(),request->{throw new java.io.IOException("SECRET_API_KEY");});assertTrue(broken.send(job()).retryable());
  }
  @Test void retryAfterHonorsSecondsAndHttpDateAndClosesBeforeProviderWindow(){
    Instant now=Instant.parse("2026-11-03T00:00:00Z");assertEquals(120,ResendMailSender.retryAfter("120",now));assertEquals(120,ResendMailSender.retryAfter("Tue, 3 Nov 2026 00:02:00 GMT",now));assertEquals(86400,ResendMailSender.retryAfter("999999999",now));
    var env=environment();var delivery=new MemberMailDelivery(env,new RuntimePolicy(env));var sender=new ResendMailSender(delivery,new ObjectMapper(),Clock.fixed(now,ZoneOffset.UTC),request->{fail("Must not call the provider after the retry window");return null;});var j=job();var expired=new MailOutbox.Lease(j.id(),j.leaseId(),j.purpose(),j.payload(),now.plusSeconds(3600),2,now.minusSeconds(23*3600));assertEquals("RETRY_WINDOW_CLOSED",sender.send(expired).code());
  }
  static byte[] body(HttpRequest request){
    var result=new java.io.ByteArrayOutputStream();request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>(){public void onSubscribe(Flow.Subscription s){s.request(Long.MAX_VALUE);}public void onNext(ByteBuffer b){byte[] x=new byte[b.remaining()];b.get(x);result.writeBytes(x);}public void onError(Throwable e){throw new AssertionError(e);}public void onComplete(){}});return result.toByteArray();
  }
}
