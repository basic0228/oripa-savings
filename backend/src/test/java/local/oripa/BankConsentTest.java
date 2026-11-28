package local.oripa;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.PlatformTransactionManager;
import local.oripa.kftc.auth.KftcAuthorizationApi;
import local.oripa.kftc.common.KftcFailure;
import local.oripa.kftc.config.KftcSettings;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BankConsentTest {
 @Test void consentingCanBeEnabledWithoutEnablingAnyMoneyMovement(){
  var env=new MockEnvironment()
    .withProperty("ORIPA_KFTC_ENVIRONMENT","SANDBOX")
    .withProperty("ORIPA_KFTC_BANK_LINK_ENABLED","true")
    .withProperty("ORIPA_KFTC_CLIENT_ID","fixture-client")
    .withProperty("ORIPA_KFTC_CLIENT_SECRET","fixture-secret");
  var scopes=java.util.Set.of("login","inquiry","transfer");
  var callback=java.net.URI.create("https://bitstobinder.com"+BankLinkHosts.PATH);
  var state="a".repeat(32);
  assertThrows(KftcFailure.class,()->new KftcAuthorizationApi(new KftcSettings(env)).prepare(callback,state,scopes));
  env.withProperty("ORIPA_KFTC_SANDBOX_CONSENT_ENABLED","true");
  var settings=new KftcSettings(env);
  assertTrue(settings.sandboxConsentEnabled());
  assertFalse(settings.sandboxTransfersEnabled());
  assertFalse(settings.sandboxTransfersReady());
  var uri=new KftcAuthorizationApi(settings).prepare(callback,state,scopes);
  assertEquals("testapi.openbanking.or.kr",uri.getHost());
  assertTrue(URLDecoder.decode(uri.getRawQuery(),StandardCharsets.UTF_8).contains("scope=login inquiry transfer"));
 }
 @Test void confirmationRequiresProviderConsentForTheExactTarget(){
  var secrets=mock(BankLinkSecrets.class);
  when(secrets.fingerprint("target")).thenReturn("target-hash");
  when(secrets.fingerprint("other")).thenReturn("other-hash");
  var links=new BankLinkService(mock(JdbcTemplate.class),mock(PlatformTransactionManager.class),
    mock(BankLinkGateway.class),secrets,mock(RuntimePolicy.class),mock(Environment.class));
  var target=new BankLinkGateway.RemoteAccount("target","004","Bank","Account","***1",true);
  var noConsent=new BankLinkGateway.RemoteAccount("target","004","Bank","Account","***1",false);
  var other=new BankLinkGateway.RemoteAccount("other","004","Bank","Another account","***1",true);
  assertFalse(links.hasConfirmedConsent("target-hash",new BankLinkGateway.Grant("subject","token",List.of(noConsent,other))));
  assertFalse(links.hasConfirmedConsent("target-hash",new BankLinkGateway.Grant("subject","token",List.of(other))));
  assertTrue(links.hasConfirmedConsent("target-hash",new BankLinkGateway.Grant("subject","token",List.of(target,other))));
 }
 @Test void consentCannotStartWhenDisabled(){
  var gateway=mock(BankLinkGateway.class);
  when(gateway.available()).thenReturn(true);
  when(gateway.environment()).thenReturn("SANDBOX");
  var secrets=mock(BankLinkSecrets.class);when(secrets.configured()).thenReturn(true);
  var links=new BankLinkService(mock(JdbcTemplate.class),mock(PlatformTransactionManager.class),
    gateway,secrets,mock(RuntimePolicy.class),mock(Environment.class));
  assertEquals("BANK_LINK_NOT_CONFIGURED",assertThrows(Api.Fault.class,()->links.startConsent(
    UUID.randomUUID(),1L,"test-session","https://bitstobinder.com"+BankLinkHosts.PATH,UUID.randomUUID())).code);
  verify(gateway,never()).authorizeConsent(anyString(),anyString());
 }
}
