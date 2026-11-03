package local.oripa.kftc;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import com.fasterxml.jackson.databind.*;
import local.oripa.kftc.common.*;
import local.oripa.kftc.config.*;
import local.oripa.kftc.auth.*;
import local.oripa.kftc.token.*;
import local.oripa.kftc.account.*;
import local.oripa.kftc.unlink.*;
import local.oripa.kftc.balance.*;
import local.oripa.kftc.http.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KftcModulesTest {
    private final ObjectMapper json=new ObjectMapper().findAndRegisterModules();
    static MockEnvironment keys() { return new MockEnvironment().withProperty("ORIPA_KFTC_CLIENT_ID","fixture-client").withProperty("ORIPA_KFTC_CLIENT_SECRET","fixture-secret"); }
    @Test void credentialsAloneCannotEnableRequests() {
        var settings=new KftcSettings(keys());assertTrue(settings.credentialsConfigured());assertFalse(settings.sandboxQueriesEnabled());
        assertFalse(settings.toString().contains("fixture-secret"));assertEquals("[REDACTED]",settings.clientSecret().toString());
        assertFalse(new KftcSettings(new MockEnvironment()).credentialsConfigured());
    }
    @Test void liveAndIncompleteSandboxConfigurationsAreRejected() {
        assertThrows(KftcFailure.class,()->new KftcSettings(keys().withProperty("ORIPA_KFTC_ENVIRONMENT","LIVE")));
        assertThrows(KftcFailure.class,()->new KftcSettings(keys().withProperty("ORIPA_KFTC_SANDBOX_QUERIES_ENABLED","true")));
        assertThrows(KftcFailure.class,()->new KftcSettings(new MockEnvironment().withProperty("ORIPA_KFTC_ENVIRONMENT","SANDBOX").withProperty("ORIPA_KFTC_SANDBOX_QUERIES_ENABLED","true")));
        assertTrue(new KftcSettings(keys().withProperty("ORIPA_KFTC_ENVIRONMENT","SANDBOX").withProperty("ORIPA_KFTC_SANDBOX_QUERIES_ENABLED","true")).sandboxQueriesEnabled());
    }
    @Test void springRegistersEachClientWithoutActivatingTheBankGateway() {
        new ApplicationContextRunner().withUserConfiguration(KftcApiConfiguration.class).withBean(ObjectMapper.class,ObjectMapper::new)
            .run(context->{assertNull(context.getStartupFailure());assertFalse(context.getBean(KftcSettings.class).sandboxQueriesEnabled());
                assertNotNull(context.getBean(KftcAuthorizationApi.class));assertNotNull(context.getBean(KftcTokenApi.class));
                assertNotNull(context.getBean(KftcAccountApi.class));assertNotNull(context.getBean(KftcUnlinkApi.class));
                assertNotNull(context.getBean(KftcBalanceApi.class));});
    }
    @Test void oauthPreparationContainsOnlyReadonlyScopesAndNoClientSecret() {
        var api=new KftcAuthorizationApi(new KftcSettings(keys()));
        URI prepared=api.prepare(URI.create("https://app.example.invalid/api/v1/bank-links/callback"),"s".repeat(43),Set.of("login","inquiry"));
        assertEquals("testapi.openbanking.or.kr",prepared.getHost());assertEquals("/oauth/2.0/authorize",prepared.getPath());
        var fields=new HashMap<String,String>();for(String part:prepared.getRawQuery().split("&")){var pair=part.split("=",2);fields.put(pair[0],URLDecoder.decode(pair[1],StandardCharsets.UTF_8));}
        assertEquals("code",fields.get("response_type"));assertEquals("inquiry login",fields.get("scope"));assertFalse(prepared.toString().contains("fixture-secret"));
        assertEquals(KftcFailure.Reason.SPECIFICATION_REQUIRED,assertThrows(KftcFailure.class,()->api.authorize(URI.create("https://app.example.invalid/callback"),"s".repeat(43),Set.of("inquiry"))).reason());
    }
    @Test void oauthRejectsInsecureCallbackAndTransferScope() {
        var api=new KftcAuthorizationApi(new KftcSettings(keys()));
        assertThrows(KftcFailure.class,()->api.prepare(URI.create("http://outside.example/callback"),"s".repeat(43),Set.of("inquiry")));
        assertThrows(KftcFailure.class,()->api.prepare(URI.create("https://app.example/callback#fragment"),"s".repeat(43),Set.of("inquiry")));
        assertThrows(KftcFailure.class,()->api.prepare(URI.create("https://app.example/callback"),"s".repeat(43),Set.of("transfer")));
        assertThrows(KftcFailure.class,()->api.prepare(URI.create("https://app.example/callback"),"short",Set.of("inquiry")));
    }
    @Test void tokenCodecsPrepareExchangeAndRefreshWithoutLoggingCredentials()throws Exception {
        var transport=mock(KftcTransport.class);var api=new KftcTokenApi(new KftcSettings(keys()),transport);
        var request=api.prepareExchange(SecretValue.of("fixture-code"),URI.create("https://app.example/callback"));
        assertEquals(KftcRequest.Encoding.FORM,request.encoding());assertEquals("authorization_code",request.fields().get("grant_type"));
        assertEquals("fixture-secret",request.fields().get("client_secret"));assertFalse(request.toString().contains("fixture-secret"));
        assertEquals("refresh_token",api.prepareRefresh(SecretValue.of("refresh-fixture")).fields().get("grant_type"));
        assertThrows(KftcFailure.class,()->api.exchange(SecretValue.of("code"),URI.create("https://app.example/callback"),Instant.now()));
        assertThrows(KftcFailure.class,()->api.refresh(SecretValue.of("refresh"),Instant.now()));verifyNoInteractions(transport);
        Instant now=Instant.parse("2026-11-04T00:00:00Z");
        var tokens=KftcTokenApi.decode(json.readTree("{\"access_token\":\"access-fixture\",\"refresh_token\":\"refresh-fixture\",\"token_type\":\"Bearer\",\"expires_in\":3600,\"scope\":\"login inquiry\"}"),now);
        assertEquals(now.plusSeconds(3600),tokens.expiresAt());assertFalse(tokens.toString().contains("access-fixture"));
        assertFalse(json.writeValueAsString(tokens).contains("access-fixture"));
    }
    @Test void malformedTokensNeverBecomeUsableTokens()throws Exception {
        for(String body:List.of("{}","{\"error\":\"fixture-secret\"}","{\"access_token\":\"x\",\"token_type\":\"Bearer\",\"expires_in\":0}","{\"access_token\":\"x\",\"token_type\":\"Basic\",\"expires_in\":3600}")) {
            var value=json.readTree(body);var failure=assertThrows(KftcFailure.class,()->KftcTokenApi.decode(value,Instant.now()));
            assertEquals(KftcFailure.Reason.INVALID_RESPONSE,failure.reason());assertFalse(failure.toString().contains("fixture-secret"));
        }
    }
    @Test void unpublishedAccountAndRevocationContractsFailBeforeAnyIo() {
        SecretValue token=SecretValue.of("fixture-token"),reference=SecretValue.of("123456789012345678901234");
        assertEquals(KftcFailure.Reason.SPECIFICATION_REQUIRED,assertThrows(KftcFailure.class,()->new KftcAccountApi().list(token)).reason());
        assertEquals(KftcFailure.Reason.SPECIFICATION_REQUIRED,assertThrows(KftcFailure.class,()->new KftcUnlinkApi().unlink(token,reference,UUID.randomUUID())).reason());
        assertNull(KftcOperation.ACCOUNT_LIST.path());assertNull(KftcOperation.ACCOUNT_UNLINK.path());
    }
    @Test void normalizedAccountsExposeAtMostFourVisibleDigits()throws Exception {
        var account=new KftcAccountApi.Account(SecretValue.of("123456789012345678901234"),"097","검수 은행","생활 계좌","000-1230000-***");
        assertEquals("****0000",account.mask());assertFalse(account.toString().contains("123456789012345678901234"));
        assertFalse(json.writeValueAsString(account).contains("123456789012345678901234"));
        assertThrows(KftcFailure.class,()->KftcValues.mask("12345678901234"));
    }
}
