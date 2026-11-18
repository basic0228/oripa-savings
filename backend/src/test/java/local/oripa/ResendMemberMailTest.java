package local.oripa;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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
}
