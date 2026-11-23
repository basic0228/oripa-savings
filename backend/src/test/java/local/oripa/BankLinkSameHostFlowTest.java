package local.oripa;

import java.net.URI;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BankLinkSameHostFlowTest {
 @ParameterizedTest
 @ValueSource(strings={BankLinkHostsTest.NEW,BankLinkHostsTest.OLD})
 void authorizationCallbackAndExchangeStayAtTheSameRegisteredHostAndOriginalSession(String origin){
  var hostTest=new BankLinkHostsTest();
  var legacyOrigin=origin.equals(BankLinkHostsTest.OLD)?BankLinkHostsTest.NEW:BankLinkHostsTest.OLD;
  var callback=origin+BankLinkHosts.PATH;
  var legacyCallback=legacyOrigin+BankLinkHosts.PATH;
  var env=hostTest.environment()
    .withProperty("ORIPA_BANK_LINK_KEY",Base64.getEncoder().encodeToString(new byte[32]))
    .withProperty("ORIPA_KFTC_SANDBOX_REGISTERED_CALLBACK_URIS",legacyCallback+","+callback);
  var policy=new RuntimePolicy(env);
  var gateway=hostTest.sandbox();
  when(gateway.available()).thenReturn(true);
  var jdbc=mock(JdbcTemplate.class);
  var manager=mock(PlatformTransactionManager.class);
  when(manager.getTransaction(any())).thenAnswer(invocation->new SimpleTransactionStatus());
  var secrets=new BankLinkSecrets(env);
  var links=new BankLinkService(jdbc,manager,gateway,secrets,policy,env);
  var hosts=new BankLinkHosts(policy,gateway,env);
  var owner=BankLinkHostsTest.TESTER;
  var originalSession="fixture-session";
  var code="fixture-code";
  when(jdbc.queryForList(startsWith("SELECT user_id FROM app_user"),eq(owner))).thenReturn(List.of(Map.of("user_id",owner)));
  when(jdbc.queryForList(startsWith("SELECT user_id FROM app_user"),eq(owner),eq(0L))).thenReturn(List.of(Map.of("user_id",owner)));
  when(jdbc.queryForMap(startsWith("SELECT generation"),eq(owner))).thenReturn(Map.of("generation",1L));
  when(gateway.authorize(anyString(),eq(callback))).thenAnswer(i->"https://testapi.openbanking.or.kr/oauth/2.0/authorize?state="+i.getArgument(0));
  var next=links.start(owner,0,originalSession,hosts.callback(hostTest.request("POST",origin,origin)));
  var state=URI.create(next.get("authorizationUrl").toString()).getRawQuery().substring("state=".length());
  assertFalse(state.isBlank());
  var id=UUID.randomUUID();
  var expiry=Timestamp.from(Instant.now().plusSeconds(600));
  when(jdbc.queryForList(startsWith("SELECT * FROM bank_link_intent WHERE state_hash"),eq(bound(callback,state))))
   .thenReturn(List.of(Map.of("status","WAITING","expires_at",expiry,"intent_id",id,"user_id",owner)));
  var controller=new BankLinkController(links,hosts,mock(BankLinkInquiryService.class),mock(BankLinkRefreshService.class));
  var wrongHost=controller.callback(state,code,null,hostTest.request("GET",legacyOrigin,null));
  assertEquals(legacyOrigin+"/#/accounts/linked?link=failed",wrongHost.getHeaders().getFirst("Location"));
  var returned=controller.callback(state,code,null,hostTest.request("GET",origin,null));
  assertEquals(303,returned.getStatusCode().value());
  assertEquals("no-referrer",returned.getHeaders().getFirst("Referrer-Policy"));
  var location=returned.getHeaders().getFirst("Location");
  assertTrue(location.startsWith(origin+"/#/accounts/linked?complete="));
  var ticket=location.substring((origin+"/#/accounts/linked?complete=").length());
  assertFalse(ticket.isBlank());
  assertFalse(location.contains(code));
  assertFalse(location.contains(state));
  when(jdbc.queryForList(startsWith("SELECT * FROM bank_link_intent WHERE ticket_hash"),eq(bound(callback,ticket)),eq(owner)))
   .thenReturn(List.of(Map.of("status","RETURNED","expires_at",expiry,"intent_id",id,"user_id",owner,"generation",1L,
     "credential_version",0L,"session_hash",BankLinkSecrets.hash(originalSession),"code_cipher",secrets.encrypt(code,owner,id,"authorization-code"))));
  assertEquals("BANK_LINK_SESSION_EXPIRED",assertThrows(Api.Fault.class,()->links.complete(owner,0,originalSession,ticket,legacyCallback)).code);
  assertEquals("BANK_LINK_SESSION_EXPIRED",assertThrows(Api.Fault.class,()->links.complete(owner,0,"other-fixture-session",ticket,callback)).code);
  verify(gateway,never()).exchange(anyString(),anyString());
  // The fixture declines the matched exchange; no provider is contacted.
  when(gateway.exchange(code,callback)).thenThrow(new IllegalStateException("fixture stops at exchange"));
  assertEquals("BANK_LINK_PROVIDER_UNAVAILABLE",assertThrows(Api.Fault.class,()->links.complete(owner,0,originalSession,ticket,callback)).code);
  verify(gateway).exchange(code,callback);
 }
 private String bound(String callback,String nonce){return BankLinkSecrets.hash(callback+"\n"+nonce);}
}
