package local.oripa.kftc.http;

import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import com.fasterxml.jackson.databind.ObjectMapper;
import local.oripa.kftc.common.*;
import local.oripa.kftc.config.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KftcTransportTest {
    final ObjectMapper json=new ObjectMapper();
    MockEnvironment env() { return new MockEnvironment().withProperty("ORIPA_KFTC_ENVIRONMENT","SANDBOX").withProperty("ORIPA_KFTC_SANDBOX_QUERIES_ENABLED","true")
        .withProperty("ORIPA_KFTC_CLIENT_ID","fixture-client").withProperty("ORIPA_KFTC_CLIENT_SECRET","fixture-secret"); }
    HttpClient client() { var http=mock(HttpClient.class);when(http.followRedirects()).thenReturn(HttpClient.Redirect.NEVER);return http; }
    KftcRequest query() { return KftcRequest.query(KftcOperation.BALANCE,Map.of("fintech_use_num","123456789012345678901234","bank_tran_id","F123456789U4BC34239Z","tran_dtime","20261104121600"),SecretValue.of("fixture-token")); }
    HttpResponse<byte[]> response(int status,String type,String body) {
        HttpResponse<byte[]> response=mock(HttpResponse.class);when(response.statusCode()).thenReturn(status);
        when(response.headers()).thenReturn(HttpHeaders.of(Map.of("Content-Type",List.of(type)),(a,b)->true));
        when(response.body()).thenReturn(body.getBytes(StandardCharsets.UTF_8));return response;
    }
    void replies(HttpClient http,HttpResponse<byte[]> response) {
        when(http.sendAsync(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any())).thenReturn(CompletableFuture.completedFuture(response));
    }
    @Test void missingActivationPreventsEveryRequest() {
        var http=client();var transport=new SandboxKftcTransport(new KftcSettings(new MockEnvironment()),json,http);clearInvocations(http);
        assertEquals(KftcFailure.Reason.DISABLED,assertThrows(KftcFailure.class,()->transport.send(query())).reason());verifyNoInteractions(http);
    }
    @Test void missingContractsAndTransfersAreBlockedBeforeHttp() {
        var http=client();var transport=new SandboxKftcTransport(new KftcSettings(env()),json,http);clearInvocations(http);
        assertEquals(KftcFailure.Reason.DISABLED,assertThrows(KftcFailure.class,()->transport.send(KftcRequest.form(KftcOperation.TOKEN,Map.of()))).reason());
        assertEquals(KftcFailure.Reason.TRANSFER_DISABLED,assertThrows(KftcFailure.class,()->transport.send(KftcRequest.json(KftcOperation.DEPOSIT,Map.of(),SecretValue.of("token")))).reason());verifyNoInteractions(http);
    }
    @Test void readonlyHttpUsesTheFixedSandboxHostAndBearerHeader() {
        var http=client();replies(http,response(200,"application/json; charset=UTF-8","{\"rsp_code\":\"A0000\"}"));
        var transport=new SandboxKftcTransport(new KftcSettings(env()),json,http);assertEquals("A0000",transport.send(query()).path("rsp_code").asText());
        var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http).sendAsync(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any());
        var request=capture.getValue();assertEquals("https",request.uri().getScheme());assertEquals("testapi.openbanking.or.kr",request.uri().getHost());
        assertEquals("GET",request.method());assertEquals("Bearer fixture-token",request.headers().firstValue("Authorization").orElseThrow());
        assertFalse(request.uri().toString().contains("fixture-token"));assertFalse(request.uri().toString().contains("fixture-secret"));
    }
    @Test void simulatorTransferActivationStillCannotSelectAProductionHost() {
        var e=env().withProperty("ORIPA_KFTC_BANK_LINK_ENABLED","true").withProperty("ORIPA_KFTC_SANDBOX_TRANSFERS_ENABLED","true").withProperty("ORIPA_KFTC_SANDBOX_CONTRACT_ACCOUNT","12345678901234").withProperty("ORIPA_KFTC_BANK_TRAN_PREFIX","M202602949U");
        var http=client();replies(http,response(200,"application/json","{\"rsp_code\":\"A0000\"}"));new SandboxKftcTransport(new KftcSettings(e),json,http).send(KftcRequest.json(KftcOperation.TRANSFER_RESULT,Map.of(),SecretValue.of("fixture-token")));
        var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http).sendAsync(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any());assertEquals("https://testapi.openbanking.or.kr/v2.0/transfer/result",capture.getValue().uri().toString());assertEquals("POST",capture.getValue().method());
        e.withProperty("ORIPA_KFTC_ENVIRONMENT","LIVE");assertThrows(KftcFailure.class,()->new KftcSettings(e));
    }
    @Test void transferFlagWithoutAContractCannotCallTheBank() {
        var e=env().withProperty("ORIPA_KFTC_BANK_LINK_ENABLED","true").withProperty("ORIPA_KFTC_SANDBOX_TRANSFERS_ENABLED","true");var http=client();var t=new SandboxKftcTransport(new KftcSettings(e),json,http);clearInvocations(http);assertThrows(KftcFailure.class,()->t.send(KftcRequest.json(KftcOperation.WITHDRAW,Map.of(),SecretValue.of("fixture-token"))));verifyNoInteractions(http);
    }
    @Test void redirectsAndErrorsAreNeverRetriedOrEchoed() {
        for(int status:List.of(302,401,429,500)) {
            var http=client();replies(http,response(status,"application/json","{\"message\":\"fixture-secret\"}"));
            var transport=new SandboxKftcTransport(new KftcSettings(env()),json,http);
            var failure=assertThrows(KftcFailure.class,()->transport.send(query()));assertEquals(KftcFailure.Reason.HTTP_REJECTED,failure.reason());
            assertFalse(failure.toString().contains("fixture-secret"));verify(http,times(1)).sendAsync(any(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any());
        }
    }
    @Test void invalidContentAndTrailingJsonAreRejected() {
        for(var fixture:List.of(List.of("text/html","<html>secret</html>"),List.of("application/json","{}{}"),List.of("application/json","[]"),List.of("application/jsonp","{}"))) {
            var http=client();replies(http,response(200,fixture.get(0),fixture.get(1)));var transport=new SandboxKftcTransport(new KftcSettings(env()),json,http);
            assertEquals(KftcFailure.Reason.INVALID_RESPONSE,assertThrows(KftcFailure.class,()->transport.send(query())).reason());
        }
    }
    @Test void deadlineCoversTheEntireResponseAndCancelsTheRequest() {
        var http=client();var pending=new CompletableFuture<HttpResponse<byte[]>>();
        when(http.sendAsync(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any())).thenReturn(pending);
        var transport=new SandboxKftcTransport(new KftcSettings(env()),json,http,Duration.ofMillis(5));
        assertEquals(KftcFailure.Reason.TIMEOUT,assertThrows(KftcFailure.class,()->transport.send(query())).reason());assertTrue(pending.isCancelled());
    }
    @Test void oversizedStreamingBodyIsCancelledBeforeBufferingItAll() {
        var body=new SandboxKftcTransport.LimitedBody();var subscription=mock(Flow.Subscription.class);body.onSubscribe(subscription);
        body.onNext(List.of(ByteBuffer.wrap(new byte[262145])));verify(subscription).cancel();assertTrue(body.getBody().toCompletableFuture().isCompletedExceptionally());
    }
    @Test void redirectFollowingClientsCannotBeInjected() {
        var http=mock(HttpClient.class);when(http.followRedirects()).thenReturn(HttpClient.Redirect.ALWAYS);
        assertThrows(KftcFailure.class,()->new SandboxKftcTransport(new KftcSettings(env()),json,http));
    }
    @Test void registeredAccountsUsesOnlyTheDocumentedQueryFields() {
        var http=client();replies(http,response(200,"application/json","{}"));
        var e=env().withProperty("ORIPA_KFTC_BANK_LINK_ENABLED","true");var transport=new SandboxKftcTransport(new KftcSettings(e),json,http);
        transport.send(KftcRequest.query(KftcOperation.REGISTERED_ACCOUNTS,Map.of("user_seq_no","1234567890","include_cancel_yn","Y","sort_order","D"),SecretValue.of("fixture-token")));
        var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http).sendAsync(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any());
        assertEquals("https://testapi.openbanking.or.kr/v2.0/account/list",capture.getValue().uri().toString().split("\\?")[0]);assertEquals("GET",capture.getValue().method());
        clearInvocations(http);assertThrows(KftcFailure.class,()->transport.send(KftcRequest.query(KftcOperation.REGISTERED_ACCOUNTS,Map.of("user_seq_no","1234567890","include_cancel_yn","Y","sort_order","D","client_secret","fixture-secret"),SecretValue.of("fixture-token"))));verifyNoInteractions(http);
    }
    @Test void recipientInquiryUsesTheFixedTestHostAndWorksForNewQueuedJobsOnAnOlderCreationFlag() {
        var e=env().withProperty("ORIPA_KFTC_BANK_LINK_ENABLED","true").withProperty("ORIPA_KFTC_SANDBOX_TRANSFERS_ENABLED","true").withProperty("ORIPA_KFTC_SANDBOX_CONTRACT_ACCOUNT","12345678901234").withProperty("ORIPA_KFTC_BANK_TRAN_PREFIX","M202602949U");
        assertFalse(new KftcSettings(e).recipientChecksEnabled());
        var http=client();replies(http,response(200,"application/json","{}"));new SandboxKftcTransport(new KftcSettings(e),json,http).send(KftcRequest.json(KftcOperation.RECIPIENT,Map.of(),SecretValue.of("fixture-token")));
        var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http).sendAsync(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any());assertEquals("https://testapi.openbanking.or.kr/v2.0/inquiry/receive",capture.getValue().uri().toString());assertEquals("POST",capture.getValue().method());
    }
    @Test void recipientInquiryRequiresTheExistingSandboxTransferConfiguration() {
        var http=client();var transport=new SandboxKftcTransport(new KftcSettings(env()),json,http);clearInvocations(http);
        assertThrows(KftcFailure.class,()->transport.send(KftcRequest.json(KftcOperation.RECIPIENT,Map.of(),SecretValue.of("fixture-token"))));verifyNoInteractions(http);
    }
    @Test void unknownQueryFieldsCannotSendCredentialsInTheUrl() {
        var http=client();var transport=new SandboxKftcTransport(new KftcSettings(env()),json,http);clearInvocations(http);
        var request=KftcRequest.query(KftcOperation.BALANCE,Map.of("client_secret","fixture-secret"),SecretValue.of("fixture-token"));
        assertEquals(KftcFailure.Reason.INVALID_REQUEST,assertThrows(KftcFailure.class,()->transport.send(request)).reason());verifyNoInteractions(http);
    }
}
