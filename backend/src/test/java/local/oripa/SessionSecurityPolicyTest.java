package local.oripa;

import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import static org.junit.jupiter.api.Assertions.*;

class SessionSecurityPolicyTest {
  final Instant start=Instant.parse("2026-11-11T00:00:00Z");
  SessionSecurityPolicy policy(Instant now){return new SessionSecurityPolicy(1800,43200,Clock.fixed(now,ZoneOffset.UTC));}
  @Test void loginSetsIdleAndAbsoluteStart(){
    MockHttpSession session=new MockHttpSession();policy(start).authenticated(session);
    assertEquals(1800,session.getMaxInactiveInterval());assertEquals(start.toEpochMilli(),session.getAttribute(SessionSecurityPolicy.AUTHENTICATED_AT));
    assertFalse(policy(start).expired(session));
  }
  @Test void boundaryExpiresEvenWhenSessionRemainsActive(){
    MockHttpSession session=new MockHttpSession();policy(start).authenticated(session);
    assertFalse(policy(start.plusSeconds(43199)).expired(session));
    assertTrue(policy(start.plusSeconds(43200)).expired(session));
    assertTrue(policy(start.plusSeconds(43201)).expired(session));
    assertEquals(start.toEpochMilli(),session.getAttribute(SessionSecurityPolicy.AUTHENTICATED_AT));
  }
  @Test void onlySuccessfulReauthenticationResetsAbsoluteStart(){
    MockHttpSession session=new MockHttpSession();policy(start).authenticated(session);
    policy(start.plusSeconds(40000)).authenticated(session);
    assertFalse(policy(start.plusSeconds(43200)).expired(session));
  }
  @Test void missingMalformedAndFutureTimestampsFailClosed(){
    MockHttpSession session=new MockHttpSession();assertTrue(policy(start).expired(null));assertTrue(policy(start).expired(session));
    session.setAttribute(SessionSecurityPolicy.AUTHENTICATED_AT,"2026-11-11");assertTrue(policy(start).expired(session));
    session.setAttribute(SessionSecurityPolicy.AUTHENTICATED_AT,start.plusSeconds(1).toEpochMilli());assertTrue(policy(start).expired(session));
  }
  @Test void invalidConfigurationFailsAtStartup(){
    Clock c=Clock.fixed(start,ZoneOffset.UTC);
    assertThrows(IllegalArgumentException.class,()->new SessionSecurityPolicy(1,43200,c));
    assertThrows(IllegalArgumentException.class,()->new SessionSecurityPolicy(86401,86401,c));
    assertThrows(IllegalArgumentException.class,()->new SessionSecurityPolicy(2,59,c));
    assertThrows(IllegalArgumentException.class,()->new SessionSecurityPolicy(1800,86401,c));
    assertThrows(IllegalArgumentException.class,()->new SessionSecurityPolicy(1800,60,c));
  }
}