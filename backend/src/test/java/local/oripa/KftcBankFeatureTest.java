package local.oripa;

import java.net.URI;
import java.time.*;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.mock.env.MockEnvironment;
import local.oripa.kftc.account.*;
import local.oripa.kftc.auth.*;
import local.oripa.kftc.balance.*;
import local.oripa.kftc.common.*;
import local.oripa.kftc.config.*;
import local.oripa.kftc.token.*;
import local.oripa.kftc.transaction.*;
import local.oripa.kftc.unlink.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KftcBankFeatureTest {
 final ObjectMapper json=new ObjectMapper();final Instant now=Instant.parse("2026-11-04T00:00:00Z");
 final KftcAuthorizationApi auth=mock(KftcAuthorizationApi.class);final KftcTokenApi tokens=mock(KftcTokenApi.class);
 final KftcAccountApi accounts=mock(KftcAccountApi.class);final KftcUnlinkApi unlink=mock(KftcUnlinkApi.class);
 final KftcBalanceApi balance=mock(KftcBalanceApi.class);final KftcTransactionApi transactions=mock(KftcTransactionApi.class);
 KftcBankLinkGateway gateway;
 @BeforeEach void setup(){var env=new MockEnvironment().withProperty("ORIPA_KFTC_ENVIRONMENT","SANDBOX").withProperty("ORIPA_KFTC_CLIENT_ID","fixture-id")
   .withProperty("ORIPA_KFTC_CLIENT_SECRET","fixture-secret").withProperty("ORIPA_KFTC_BANK_LINK_ENABLED","true")
   .withProperty("ORIPA_KFTC_SANDBOX_QUERIES_ENABLED","true").withProperty("ORIPA_KFTC_BANK_TRAN_PREFIX","F123456789U");
  gateway=new KftcBankLinkGateway(new KftcSettings(env),auth,tokens,accounts,unlink,balance,transactions,json,Clock.fixed(now,ZoneOffset.UTC));}
 KftcTokenApi.Tokens token(Set<String> scopes,Instant expiry){return new KftcTokenApi.Tokens(SecretValue.of("fixture-access"),SecretValue.of("fixture-refresh"),expiry,scopes,SecretValue.of("1000000001"));}
 void verifiedFixture(){gateway=spy(gateway);doReturn(true).when(gateway).contractsReady();}
 @Test void disabledConfigurationCannotStartBankRegistration(){gateway=new KftcBankLinkGateway(new KftcSettings(new MockEnvironment()),auth,tokens,accounts,unlink,balance,transactions,json,Clock.fixed(now,ZoneOffset.UTC));assertFalse(gateway.available());assertFalse(gateway.queriesAvailable());assertEquals("UNCONFIGURED",gateway.provider());assertThrows(KftcFailure.class,()->gateway.authorize("s".repeat(32),"https://app.example/callback"));verifyNoInteractions(auth,tokens,accounts,unlink,balance,transactions);}
 @Test void theApplicationGatewayDelegatesConsentAndMapsNormalizedAccountGrants(){verifiedFixture();String callback="https://app.example/callback";
  when(auth.authorize(URI.create(callback),"s".repeat(32),Set.of("login","inquiry"))).thenReturn(URI.create("https://testapi.openbanking.or.kr/consent"));
  assertEquals("https://testapi.openbanking.or.kr/consent",gateway.authorize("s".repeat(32),callback));
  when(tokens.exchange(any(),eq(URI.create(callback)),eq(now))).thenReturn(token(Set.of("login","inquiry"),now.plusSeconds(3600)));
  when(accounts.profile(any(),any())).thenReturn(new KftcAccountApi.Profile("1000000001",List.of(new KftcAccountApi.Account(SecretValue.of("123456789012345678901234"),"097","검수 은행","생활 계좌","1234-****"))));
  var grant=gateway.exchange("fixture-code",callback);assertEquals("1000000001",grant.subject());assertEquals(1,grant.accounts().size());
  assertEquals("fixture-access",gateway.usable(grant.credential()).reveal());assertFalse(grant.toString().contains("fixture-access"));assertFalse(grant.accounts().toString().contains("123456789012345678901234"));
 }
 @Test void linkedCredentialsFeedTheBalanceApiAndRegisteredTransactionPrefix(){verifiedFixture();var credential=gateway.encode(token(Set.of("login","inquiry"),now.plusSeconds(3600)));
  when(balance.read(any(),any(),anyString(),anyString())).thenReturn(new KftcBalanceApi.Balance(1000,1000,"검수 은행","1","생활"));
  assertEquals(1000,gateway.balance(credential,"123456789012345678901234").balanceKrw());
  verify(balance).read(argThat(t->t.reveal().equals("fixture-access")),argThat(r->r.reveal().equals("123456789012345678901234")),matches("F123456789U[A-Z0-9]{9}"),eq("20261104090000"));
 }
 @Test void expiredOrWrongScopeCredentialsCannotCallInquiryApis(){verifiedFixture();for(var token:List.of(token(Set.of("inquiry"),now.minusSeconds(1)),token(Set.of("transfer"),now.plusSeconds(3600)))){
  String credential=gateway.encode(token);assertEquals(422,assertThrows(Api.Fault.class,()->gateway.balance(credential,"123456789012345678901234")).status);
 }verifyNoInteractions(balance,transactions);}
 @Test void unlinkAndTransactionPagingReachTheirRespectiveModules(){verifiedFixture();String credential=gateway.encode(token(Set.of("login","inquiry"),now.plusSeconds(3600))),reference="123456789012345678901234";
  when(accounts.profile(any(),any())).thenReturn(new KftcAccountApi.Profile("1000000001",List.of(new KftcAccountApi.Account(SecretValue.of(reference),"097","검수 은행","생활 계좌","****1001"))));
  UUID operation=UUID.randomUUID();gateway.unlink(credential,reference,operation.toString());verify(unlink).unlink(any(),argThat(r->r.reveal().equals(reference)),matches("F123456789U[A-Z0-9]{9}"));
  var from=LocalDate.of(2026,11,1);gateway.transactions(credential,reference,from,from.plusDays(2),"I","TRACE1");
  verify(transactions).read(any(),argThat(q->q.fromDate().equals(from)&&q.direction()==KftcTransactionApi.Direction.I&&q.previousTrace().equals("TRACE1")&&q.order()==KftcTransactionApi.Order.D));
 }
 @Test void disabledInquiryDoesNotTouchTheDatabase(){var disabled=mock(BankLinkGateway.class);var jdbc=mock(org.springframework.jdbc.core.JdbcTemplate.class);
  var service=new BankLinkInquiryService(jdbc,disabled,new BankLinkSecrets(new MockEnvironment()),json);
  assertEquals(503,assertThrows(Api.Fault.class,()->service.balance(UUID.randomUUID(),0,UUID.randomUUID())).status);verifyNoInteractions(jdbc);
 }
 @Test void refreshReusesStoredConsentAndPreservesTheProvidersMaskPositions(){
  String credential=gateway.encode(token(Set.of("login","inquiry"),now.plusSeconds(3600)));
  when(accounts.profile(any(),any())).thenReturn(new KftcAccountApi.Profile("1000000001",List.of(new KftcAccountApi.Account(SecretValue.of("123456789012345678901234"),"004","검수은행","생활","1234-****"))));
  var result=gateway.refresh(credential);assertEquals("1234-****",result.accounts().get(0).mask());assertEquals(credential,result.credential());verifyNoInteractions(auth,tokens);
 }
}
