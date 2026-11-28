package local.oripa;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BankLinkHostsTest {
 static final String OLD="https://oripa-app-production.up.railway.app";
 static final String NEW="https://bitstobinder.com";
 static final UUID TESTER=UUID.fromString("00000000-0000-4000-8000-000000000187");

 MockEnvironment environment(){
  return new MockEnvironment().withProperty("oripa.runtime","RAILWAY_MOCK")
   .withProperty("oripa.allowed-origin",OLD).withProperty("oripa.cookie-secure","true")
   .withProperty("server.servlet.session.cookie.secure","true")
   .withProperty("ORIPA_KFTC_SANDBOX_MEMBER_IDS",TESTER.toString());
 }
 BankLinkGateway sandbox(){
  var gateway=mock(BankLinkGateway.class);
  when(gateway.environment()).thenReturn("SANDBOX");
  return gateway;
 }
 MockHttpServletRequest request(String method,String origin,String from){
  var request=new MockHttpServletRequest();
  request.setMethod(method);request.setSecure(true);request.addHeader("Host",origin.substring(8));
  if(from!=null)request.addHeader("Origin",from);
  return request;
 }
 @Test void canonicalCallbackRemainsSupportedWhenExplicitlyConfiguredButDoesNotGrantCustomHost(){
  var env=environment().withProperty("ORIPA_KFTC_SANDBOX_REGISTERED_CALLBACK_URIS",OLD+BankLinkHosts.PATH);
  var hosts=new BankLinkHosts(new RuntimePolicy(env),sandbox(),env);
  assertEquals(OLD+BankLinkHosts.PATH,hosts.callback(request("POST",OLD,OLD)));
  assertEquals(OLD+BankLinkHosts.PATH,hosts.callback(request("GET",OLD,null)));
  assertFalse(hosts.allows(TESTER,request("GET",NEW,null)));
  assertNull(hosts.callback(request("GET",NEW,null)));
 }
 @Test void exactRegisteredHostAndSameOriginGateMutatingRequests(){
  var env=environment().withProperty("ORIPA_KFTC_SANDBOX_REGISTERED_CALLBACK_URIS",OLD+BankLinkHosts.PATH+","+NEW+BankLinkHosts.PATH);
  var gateway=sandbox();
  var hosts=new BankLinkHosts(new RuntimePolicy(env),gateway,env);
  assertTrue(hosts.allows(TESTER,request("POST",NEW,NEW)));
  assertEquals(NEW+BankLinkHosts.PATH,hosts.callback(request("GET",NEW,null)));
  assertNull(hosts.callback(request("POST",NEW,null)));
  assertNull(hosts.callback(request("POST",NEW,OLD)));
  assertNull(hosts.callback(request("GET","https://unapproved.example",null)));
  var insecure=request("POST",NEW,NEW);insecure.setSecure(false);assertNull(hosts.callback(insecure));
  assertFalse(hosts.allows(UUID.randomUUID(),request("GET",NEW,null)));
  when(gateway.transferConsentEnabled()).thenReturn(true);
  assertTrue(hosts.allows(TESTER,request("GET",NEW,null)));
  assertFalse(hosts.allows(UUID.randomUUID(),request("GET",NEW,null)));
  when(gateway.sandboxTransferActionsEnabled()).thenReturn(true);
  assertFalse(hosts.allows(TESTER,request("GET",NEW,null)));
 }
 @Test void existingPublicReadOnlyGatewayKeepsItsCanonicalCallback(){
  var env=environment();
  var gateway=mock(BankLinkGateway.class);
  when(gateway.environment()).thenReturn("READ_ONLY");
  var hosts=new BankLinkHosts(new RuntimePolicy(env),gateway,env);
  assertTrue(hosts.allows(TESTER,request("POST",NEW,NEW)));
  assertEquals(OLD+BankLinkHosts.PATH,hosts.callback(request("POST",NEW,NEW)));
  assertEquals(OLD+BankLinkHosts.PATH,hosts.callback(request("GET",OLD,null)));
 }
 @Test void unconfiguredAndMalformedCallbackUrisFailClosed(){
  var env=environment();
  assertNull(new BankLinkHosts(new RuntimePolicy(env),sandbox(),env).callback(request("GET",OLD,null)));
  env.withProperty("ORIPA_KFTC_SANDBOX_REGISTERED_CALLBACK_URIS",NEW+BankLinkHosts.PATH+"?unexpected=1");
  assertThrows(IllegalStateException.class,()->new BankLinkHosts(new RuntimePolicy(env),sandbox(),env));
 }
}
