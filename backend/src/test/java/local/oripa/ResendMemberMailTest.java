package local.oripa;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResendMemberMailTest {
  private static MockEnvironment production() {
    return new MockEnvironment()
        .withProperty("oripa.runtime", "RAILWAY_MOCK")
        .withProperty("oripa.allowed-origin", "https://oripa-app-production.up.railway.app")
        .withProperty("oripa.cookie-secure", "true")
        .withProperty("server.servlet.session.cookie.secure", "true")
        .withProperty("oripa.resend.api-key", "re_unit_test");
  }

  @Test void refusesMissingKeyAndUnapprovedLinkOrigin() {
    MockEnvironment missing = production().withProperty("oripa.resend.api-key", "");
    MockEnvironment external = production().withProperty("oripa.resend.link-origin", "https://other.example");
    HttpClient http = mock(HttpClient.class);
    assertThrows(IllegalStateException.class, () -> new ResendMemberMail(missing, new RuntimePolicy(missing), http));
    assertThrows(IllegalStateException.class, () -> new ResendMemberMail(external, new RuntimePolicy(external), http));
    verifyNoInteractions(http);
  }

  @Test void retriesAnAmbiguousResponseWithTheSameIdempotencyKey() throws Exception {
    HttpClient http = mock(HttpClient.class);
    @SuppressWarnings("unchecked")
    HttpResponse<Void> response = mock(HttpResponse.class);
    when(response.statusCode()).thenReturn(202);
    when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<Void>>any()))
        .thenThrow(new IOException()).thenReturn(response);
    MockEnvironment environment = production();
    UUID id = UUID.randomUUID();

    try (ResendMemberMail mail = new ResendMemberMail(environment, new RuntimePolicy(environment), http)) {
      assertEquals(ResendMemberMail.Result.SENT, mail.send(id, new MemberMailDelivery.Message(
          "VERIFY_EMAIL", "test@example.invalid", mail.origin + "/#/verify-email?token=fixture")));
    }

    ArgumentCaptor<HttpRequest> requests = ArgumentCaptor.forClass(HttpRequest.class);
    verify(http, times(2)).send(requests.capture(), any());
    for (HttpRequest request : requests.getAllValues()) {
      assertEquals("https://api.resend.com/emails", request.uri().toString());
      assertEquals("POST", request.method());
      assertEquals("oripa-member-mail/" + id, request.headers().firstValue("Idempotency-Key").orElseThrow());
    }
  }
  private static String requestBody(HttpRequest request) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    CompletableFuture<String> body = new CompletableFuture<>();
    request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
      public void onSubscribe(Flow.Subscription subscription) { subscription.request(Long.MAX_VALUE); }
      public void onNext(ByteBuffer buffer) {
        byte[] chunk = new byte[buffer.remaining()];
        buffer.get(chunk);
        bytes.writeBytes(chunk);
      }
      public void onError(Throwable error) { body.completeExceptionally(error); }
      public void onComplete() { body.complete(bytes.toString(StandardCharsets.UTF_8)); }
    });
    return body.get(2, TimeUnit.SECONDS);
  }

  @Test void shipsBrandedHtmlAndTextForBothPurposesWithoutRemoteAssets() throws Exception {
    HttpClient http = mock(HttpClient.class);
    @SuppressWarnings("unchecked")
    HttpResponse<Void> response = mock(HttpResponse.class);
    when(response.statusCode()).thenReturn(202);
    when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<Void>>any()))
        .thenReturn(response);
    MockEnvironment environment = production();
    try (ResendMemberMail mail = new ResendMemberMail(environment, new RuntimePolicy(environment), http)) {
      for (var purpose : MemberMailTemplate.Purpose.values()) {
        var message = new MemberMailDelivery.Message(purpose.name(), "test@example.invalid",
            mail.origin + "/#/" + purpose.route + "?token=fixture");
        assertEquals(ResendMemberMail.Result.SENT, mail.send(UUID.randomUUID(), message));
      }
    }
    ArgumentCaptor<HttpRequest> requests = ArgumentCaptor.forClass(HttpRequest.class);
    verify(http, times(2)).send(requests.capture(), any());
    var json = new ObjectMapper();
    for (int i = 0; i < requests.getAllValues().size(); i++) {
      var body = json.readTree(requestBody(requests.getAllValues().get(i)));
      var purpose = MemberMailTemplate.Purpose.values()[i];
      String expiry = i == 0 ? "24시간" : "30분";
      assertEquals("noreply@auth.bitstobinder.com", body.get("from").asText());
      assertEquals("[티끌 모아 도감] " + purpose.title + " 안내", body.get("subject").asText());
      assertEquals("test@example.invalid", body.get("to").get(0).asText());
      String link = "https://bitstobinder.com/#/" + purpose.route + "?token=fixture";
      for (String format : new String[]{"text", "html"}) {
        var content = body.get(format).asText();
        assertTrue(content.contains(link));
        assertTrue(content.contains(expiry));
        assertTrue(content.contains("본인이 요청하지 않았다면 이 메일을 무시해 주세요."));
        assertTrue(content.contains("이메일로 비밀번호나 인증 정보를 요구하지 않아요."));
        assertFalse(content.contains("test@example.invalid"));
      }
      String html = body.get("html").asText();
      assertTrue(html.contains("lang=\"ko\""));
      assertTrue(html.contains("href=\"" + link + "\""));
      assertFalse(html.contains("<img"));
      assertFalse(html.contains("<script"));
    }
  }

  @Test void escapesHtmlAndRefusesUnexpectedHostOrRoute() {
    assertEquals("&lt;&gt;&amp;&quot;&#39;", MemberMailTemplate.htmlEscape("<>&\"'"));
    assertThrows(IllegalArgumentException.class, () -> MemberMailTemplate.render(
        MemberMailTemplate.Purpose.VERIFY_EMAIL, "https://bitstobinder.com",
        "https://other.example/#/verify-email?token=fixture"));
    assertThrows(IllegalArgumentException.class, () -> MemberMailTemplate.render(
        MemberMailTemplate.Purpose.VERIFY_EMAIL, "https://bitstobinder.com",
        "https://bitstobinder.com/#/reset-password?token=fixture"));
    var content = MemberMailTemplate.render(MemberMailTemplate.Purpose.VERIFY_EMAIL,
        "https://allowed.up.railway.app", "https://allowed.up.railway.app/#/verify-email?token=fixture");
    assertTrue(content.text().contains("도메인이 allowed.up.railway.app인지"));
  }

}
