package local.oripa;

import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SessionVersionFilterTest {
  final Instant now=Instant.parse("2026-11-11T00:00:00Z");
  final Db db=mock(Db.class);
  final org.springframework.security.crypto.password.PasswordEncoder encoder=mock(org.springframework.security.crypto.password.PasswordEncoder.class);
  final SessionSecurityPolicy policy=new SessionSecurityPolicy(1800,43200,Clock.fixed(now,ZoneOffset.UTC));
  final AuthService auth=new AuthService(db,encoder,mock(CollectorService.class));
  final SessionVersionFilter filter=new SessionVersionFilter(auth,new ObjectMapper(),policy);
  final MockHttpServletRequest request=new MockHttpServletRequest("GET","/api/v1/me/accounts");
  final MockHttpServletResponse response=new MockHttpServletResponse();
  final MockHttpSession session=new MockHttpSession();
  final AtomicBoolean called=new AtomicBoolean();
  @BeforeEach void setup(){request.setSession(session);policy.authenticated(session);SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new SecurityConfig.Member(UUID.randomUUID(),"synthetic@example.invalid","test",4),null,List.of()));}
  @AfterEach void clear(){SecurityContextHolder.clearContext();}
  void run()throws Exception{filter.doFilter(request,response,(req,res)->{called.set(true);if(SecurityConfig.memberOrNull()==null)((HttpServletResponse)res).setStatus(401);});}
  @Test void validVersionContinues()throws Exception{when(db.one(anyString(),anyMap())).thenReturn(Map.of("status","ACTIVE","credential_version",4));run();assertTrue(called.get());assertEquals(200,response.getStatus());assertFalse(session.isInvalid());}
  @Test void expiredSessionRevokesBeforeDatabaseLookup()throws Exception{session.setAttribute(SessionSecurityPolicy.AUTHENTICATED_AT,now.minusSeconds(43200).toEpochMilli());run();assertTrue(session.isInvalid());assertNull(SecurityConfig.memberOrNull());assertEquals(401,response.getStatus());verifyNoInteractions(db);}
  @Test void preUpgradeSessionRequiresFreshLogin()throws Exception{session.removeAttribute(SessionSecurityPolicy.AUTHENTICATED_AT);run();assertTrue(session.isInvalid());assertEquals(401,response.getStatus());verifyNoInteractions(db);}
  @Test void passwordResetVersionRevokes()throws Exception{when(db.one(anyString(),anyMap())).thenReturn(Map.of("status","ACTIVE","credential_version",5));run();assertTrue(session.isInvalid());assertEquals(401,response.getStatus());}
  @Test void inactiveMemberRevokes()throws Exception{when(db.one(anyString(),anyMap())).thenReturn(Map.of("status","DISABLED","credential_version",4));run();assertTrue(session.isInvalid());assertEquals(401,response.getStatus());}
  @Test void missingVersionFailsClosed()throws Exception{when(db.one(anyString(),anyMap())).thenReturn(Map.of("status","ACTIVE"));run();assertTrue(session.isInvalid());assertEquals(401,response.getStatus());}
  @Test void databaseOutageNeverInvokesProtectedHandler()throws Exception{when(db.one(anyString(),anyMap())).thenThrow(new DataAccessResourceFailureException("synthetic-secret-do-not-echo"));run();assertFalse(called.get());assertEquals(503,response.getStatus());assertFalse(response.getContentAsString().contains("synthetic-secret"));assertFalse(session.isInvalid());}
}