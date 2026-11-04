package local.oripa.kftc;

import java.net.*;import java.net.http.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.concurrent.*;
import org.junit.jupiter.api.Test;import org.mockito.ArgumentCaptor;import org.springframework.mock.env.MockEnvironment;import com.fasterxml.jackson.databind.*;
import local.oripa.kftc.account.*;import local.oripa.kftc.common.*;import local.oripa.kftc.config.*;import local.oripa.kftc.http.*;import local.oripa.kftc.token.*;import local.oripa.kftc.unlink.*;
import static org.junit.jupiter.api.Assertions.*;import static org.mockito.Mockito.*;

class KftcRegistrationTest {
 final ObjectMapper json=new ObjectMapper();final SecretValue access=SecretValue.of("fixture-access"),subject=SecretValue.of("1000000001");
 String row="{\"fintech_use_num\":\"123456789012345678901234\",\"bank_code_std\":\"004\",\"bank_name\":\"검수은행\",\"account_alias\":\"생활\",\"account_num_masked\":\"1234-****\",\"inquiry_agree_yn\":\"Y\"}";
 String profile(String rows,int count){return "{\"rsp_code\":\"A0000\",\"user_seq_no\":\"1000000001\",\"res_cnt\":\""+count+"\",\"res_list\":["+rows+"]}";}
 @Test void profileUsesProviderIdentityFiltersConsentAndDiscardsPersonalInformation()throws Exception{
  var transport=mock(KftcTransport.class);when(transport.send(any())).thenReturn(json.readTree(profile(row,1)));var result=new KftcAccountApi(transport).profile(access,subject);
  assertEquals("1000000001",result.subject());assertEquals("1234-****",result.accounts().get(0).mask());assertFalse(result.toString().contains("1000000001"));
  var capture=ArgumentCaptor.forClass(KftcRequest.class);verify(transport).send(capture.capture());assertEquals(Map.of("user_seq_no","1000000001"),capture.getValue().fields());assertEquals(KftcOperation.ACCOUNT_LIST,capture.getValue().operation());
  when(transport.send(any())).thenReturn(json.readTree(profile(row.replace("\"Y\"","\"N\""),1)));assertTrue(new KftcAccountApi(transport).profile(access,subject).accounts().isEmpty());
 }
 @Test void wrongOwnerCountDuplicateReferenceAndUnmaskedAccountAreRejected()throws Exception{
  for(String body:List.of(profile(row,1).replace("1000000001","1000000002"),profile(row,2),profile(row+","+row,2),profile(row.replace("1234-****","12345678901234"),1))){var transport=mock(KftcTransport.class);when(transport.send(any())).thenReturn(json.readTree(body));assertThrows(KftcFailure.class,()->new KftcAccountApi(transport).profile(access,subject));}
 }
 @Test void cancellationCorrelatesReceiptAndAcceptsOnlyDocumentedAlreadyRemovedCodes()throws Exception{
  for(String code:List.of("000","551","555","556","999")){var transport=mock(KftcTransport.class);when(transport.send(any())).thenReturn(json.readTree("{\"rsp_code\":\"A0000\",\"bank_rsp_code\":\""+code+"\",\"bank_tran_id\":\"F123456789U123456789\"}"));var api=new KftcUnlinkApi(transport);if(code.equals("999"))assertThrows(KftcFailure.class,()->api.unlink(access,SecretValue.of("123456789012345678901234"),"F123456789U123456789"));else api.unlink(access,SecretValue.of("123456789012345678901234"),"F123456789U123456789");}
 }
 @Test void sandboxTransportSendsTokensInFormAndCancellationAsInquiryJson()throws Exception{
  var env=new MockEnvironment().withProperty("ORIPA_KFTC_ENVIRONMENT","SANDBOX").withProperty("ORIPA_KFTC_BANK_LINK_ENABLED","true").withProperty("ORIPA_KFTC_CLIENT_ID","fixture-client").withProperty("ORIPA_KFTC_CLIENT_SECRET","fixture-secret");
  var http=mock(HttpClient.class);when(http.followRedirects()).thenReturn(HttpClient.Redirect.NEVER);var response=mock(HttpResponse.class);when(response.statusCode()).thenReturn(200);when(response.headers()).thenReturn(HttpHeaders.of(Map.of("Content-Type",List.of("application/json")),(a,b)->true));when(response.body()).thenReturn("{}".getBytes(StandardCharsets.UTF_8));when(http.sendAsync(any(HttpRequest.class),any(HttpResponse.BodyHandler.class))).thenReturn(CompletableFuture.completedFuture(response));
  var settings=new KftcSettings(env);var transport=new SandboxKftcTransport(settings,json,http);transport.send(new KftcTokenApi(settings,transport).prepareExchange(SecretValue.of("fixture-code"),URI.create("https://app.example/callback")));
  transport.send(KftcRequest.json(KftcOperation.ACCOUNT_UNLINK,Map.of("bank_tran_id","F123456789U123456789","scope","inquiry","fintech_use_num","123456789012345678901234"),access));
  var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http,times(2)).sendAsync(capture.capture(),any(HttpResponse.BodyHandler.class));var requests=capture.getAllValues();
  assertEquals("POST",requests.get(0).method());assertEquals("/oauth/2.0/token",requests.get(0).uri().getPath());assertFalse(requests.get(0).uri().toString().contains("fixture-secret"));assertTrue(requests.get(0).headers().firstValue("Content-Type").orElseThrow().startsWith("application/x-www-form-urlencoded"));
  assertEquals("/v2.0/account/cancel",requests.get(1).uri().getPath());assertEquals("Bearer fixture-access",requests.get(1).headers().firstValue("Authorization").orElseThrow());
  assertThrows(KftcFailure.class,()->transport.send(KftcRequest.json(KftcOperation.ACCOUNT_UNLINK,Map.of("bank_tran_id","F123456789U123456789","scope","unsupported","fintech_use_num","123456789012345678901234"),access)));
 }
}
