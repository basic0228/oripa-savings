package local.oripa;

import java.time.*;
import java.util.*;
import jakarta.servlet.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false"})
@Import(AuthSessionBoundaryPostgresTest.Setup.class)
class AuthSessionBoundaryPostgresTest {
  static class MutableClock extends Clock {
    volatile Instant now=Instant.now();
    public ZoneId getZone(){return ZoneOffset.UTC;}
    public Clock withZone(ZoneId zone){return this;}
    public Instant instant(){return now;}
  }
  @TestConfiguration static class Setup {
    @Bean @Primary MutableClock sessionBoundaryClock(){return new MutableClock();}
  }
  @Autowired TestRestTemplate http;
  @Autowired ObjectMapper json;
  @Autowired ServletContext servletContext;
  @Autowired SessionSecurityPolicy sessions;
  @Autowired MutableClock clock;
  @BeforeEach void resetClock(){clock.now=Instant.now();}

  @Test void containerOnlyAcceptsCookieSessionTracking(){
    assertEquals(Set.of(SessionTrackingMode.COOKIE),servletContext.getEffectiveSessionTrackingModes());
  }

  @Test void actualHttpSessionExpiresAbsolutelyAndAllowsFreshLogin()throws Exception{
    assertSame(clock,sessions.clock);
    AuthClient client=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();
    assertEquals(201,client.register(email,password,"세션검수").status());
    assertEquals(200,client.login(email,password).status());
    String active=client.cookie("ORIPA_SESSION");assertFalse(active.isEmpty());
    assertEquals(200,client.get("/me/accounts").status());
    clock.now=clock.now.plusMillis(sessions.absoluteMillis-1);
    assertEquals(200,client.get("/me/accounts").status());
    clock.now=clock.now.plusMillis(1);
    assertEquals(active,client.cookie("ORIPA_SESSION")); // Still the same browser cookie, not idle expiration.
    assertEquals(401,client.get("/me/accounts").status());
    assertEquals(false,client.get("/auth/session").data().get("authenticated"));
    assertEquals(200,client.login(email,password).status());
    assertEquals(200,client.get("/me/accounts").status());
  }

  @Test void urlCarriedSessionCannotAuthenticateWithoutCookie()throws Exception{
    AuthClient client=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();
    assertEquals(201,client.register(email,password,"경계검수").status());assertEquals(200,client.login(email,password).status());
    assertEquals(200,client.get("/me/accounts").status());
    String active=client.cookie("ORIPA_SESSION");assertFalse(active.isEmpty());
    var request=java.net.http.HttpRequest.newBuilder(java.net.URI.create(http.getRootUri()+"/api/v1/me/accounts;jsessionid="+active)).GET().build();
    var response=java.net.http.HttpClient.newHttpClient().send(request,java.net.http.HttpResponse.BodyHandlers.discarding());
    assertTrue(response.statusCode()==400||response.statusCode()==401);
  }
}