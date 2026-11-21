package local.oripa;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpSession;
import com.fasterxml.jackson.databind.ObjectMapper;
import static local.oripa.Api.obj;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.runtime=RAILWAY_MOCK","oripa.allowed-origin=https://oripa-app-production.up.railway.app","oripa.cookie-secure=true","server.servlet.session.cookie.secure=true","oripa.worker-enabled=false","oripa.mail-delivery=DISABLED","oripa.owned-test-transfer-enabled=true","oripa.collector-qa-enabled=true"})
@AutoConfigureMockMvc(print=MockMvcPrint.NONE)
class PublicSecurityPostgresTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  MockHttpServletRequestBuilder publicGet(String path){return get(path).secure(true).header("Host","oripa-app-production.up.railway.app").header("Origin","https://oripa-app-production.up.railway.app");}
  @Test void explicitPublicCatalogKeepsPrivateReadsProtected()throws Exception{mvc.perform(publicGet("/api/v1/packs")).andExpect(status().isOk()).andExpect(header().exists("Content-Security-Policy")).andExpect(header().string("Strict-Transport-Security","max-age=31536000"));mvc.perform(publicGet("/api/v1/catalog/cards")).andExpect(status().isNotFound());mvc.perform(publicGet("/api/v1/me/collection")).andExpect(status().isUnauthorized());mvc.perform(publicGet("/api/v1/packs/30000000-0000-4000-8000-000000000001/transfer-preview?sourceAccountId=40000000-0000-4000-8000-000000000001&targetAccountId=40000000-0000-4000-8000-000000000002")).andExpect(status().isUnauthorized());}
  @Test void foreignOriginHostAndPlainHttpAreDenied()throws Exception{mvc.perform(get("/api/v1/packs").secure(true).header("Host","oripa-app-production.up.railway.app").header("Origin","https://untrusted.example")).andExpect(status().isForbidden());mvc.perform(get("/api/v1/packs").secure(true).header("Host","untrusted.example")).andExpect(status().isForbidden());mvc.perform(get("/api/v1/packs").header("Host","oripa-app-production.up.railway.app")).andExpect(status().isForbidden());}
  @Test void csrfCookieIsSecureAndPublicHealthHasNoDatabaseIdentity()throws Exception{var response=mvc.perform(publicGet("/api/v1/auth/session")).andExpect(status().isOk()).andReturn().getResponse();var cookie=response.getCookie("ORIPA_XSRF");assertNotNull(cookie);assertTrue(cookie.getSecure());assertEquals("Strict",cookie.getAttribute("SameSite"));mvc.perform(post("/api/v1/auth/login").secure(true).header("Host","oripa-app-production.up.railway.app").header("Origin","https://oripa-app-production.up.railway.app").contentType("application/json").content("{}")).andExpect(status().isForbidden());mvc.perform(get("/api/v1/mock/health").header("Host","healthcheck.railway.app")).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("UP")).andExpect(jsonPath("$.data.database").doesNotExist()).andExpect(jsonPath("$.data.databaseRole").doesNotExist());}
  @Test void customDomainSecurityChainPreservesCookiesCsrfAndCors()throws Exception {
    var response=mvc.perform(get("/api/v1/auth/session").secure(true).header("Host","bitstobinder.com").header("Origin","https://bitstobinder.com"))
      .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin","https://bitstobinder.com"))
      .andReturn().getResponse();
    var cookie=response.getCookie("ORIPA_XSRF");assertNotNull(cookie);assertTrue(cookie.getSecure());assertEquals("Strict",cookie.getAttribute("SameSite"));
    mvc.perform(post("/api/v1/auth/login").secure(true).header("Host","bitstobinder.com").header("Origin","https://bitstobinder.com").contentType("application/json").content("{}"))
      .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("CSRF_INVALID"));
    mvc.perform(options("/api/v1/auth/login").secure(true).header("Host","bitstobinder.com").header("Origin","https://bitstobinder.com").header("Access-Control-Request-Method","POST").header("Access-Control-Request-Headers","X-ORIPA-CSRF,Content-Type"))
      .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin","https://bitstobinder.com"));
    mvc.perform(get("/api/v1/me/collection").secure(true).header("Host","bitstobinder.com"))
      .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/packs").secure(true).header("Host","bitstobinder.com").header("Origin","https://evil.example"))
      .andExpect(status().isForbidden());
  }
  MockHttpServletRequestBuilder publicPost(String path){
    return post(path).secure(true).header("Host","oripa-app-production.up.railway.app")
      .header("Origin","https://oripa-app-production.up.railway.app").contentType("application/json");
  }
  @Test void publicRankingAllowsReversibleConsentButNeverCountsIneligibleReceiptModes()throws Exception{
    var board="/api/v1/collectors/today";
    var profile="/api/v1/me/collector-profile";
    mvc.perform(publicGet(board)).andExpect(status().isUnauthorized());
    mvc.perform(publicGet(profile)).andExpect(status().isUnauthorized());
    var csrf=mvc.perform(publicGet("/api/v1/auth/session")).andReturn().getResponse().getCookie("ORIPA_XSRF");
    assertNotNull(csrf);
    String email=AuthClient.email(),password=AuthClient.password();
    mvc.perform(publicPost("/api/v1/auth/register").cookie(csrf).header("X-ORIPA-CSRF",csrf.getValue())
      .content(json.writeValueAsString(obj("email",email,"password",password,"nickname","Private Member Fixture"))))
      .andExpect(status().isCreated());
    var loggedIn=mvc.perform(publicPost("/api/v1/auth/login").cookie(csrf).header("X-ORIPA-CSRF",csrf.getValue())
      .content(json.writeValueAsString(obj("email",email,"password",password)))).andExpect(status().isOk()).andReturn();
    var session=(MockHttpSession)loggedIn.getRequest().getSession(false);assertNotNull(session);
    csrf=mvc.perform(publicGet("/api/v1/auth/session").session(session)).andReturn().getResponse().getCookie("ORIPA_XSRF");
    assertNotNull(csrf);
    mvc.perform(publicGet(profile).session(session)).andExpect(status().isOk())
      .andExpect(jsonPath("$.data.available").value(true)).andExpect(jsonPath("$.data.participating").value(false))
      .andExpect(jsonPath("$.data.nickname").doesNotExist());
    mvc.perform(publicPost(profile).session(session).content("{\"participating\":true}")).andExpect(status().isForbidden());
    mvc.perform(publicPost(profile).session(session).cookie(csrf).header("X-ORIPA-CSRF",csrf.getValue())
      .content(json.writeValueAsString(obj("participating",true,"nickname","Notebook Star")))).andExpect(status().isOk())
      .andExpect(jsonPath("$.data.participating").value(true)).andExpect(jsonPath("$.data.nickname").value("Notebook Star"));
    mvc.perform(publicGet(board).session(session)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
      .andExpect(jsonPath("$.data.available").value(true)).andExpect(jsonPath("$.data.items").isEmpty())
      .andExpect(jsonPath("$.data.nickname").doesNotExist());
    mvc.perform(publicGet("/api/v1/me/savings-summary")).andExpect(status().isUnauthorized());
    mvc.perform(publicGet("/api/v1/me/savings-summary").session(session)).andExpect(status().isOk())
      .andExpect(jsonPath("$.data.state").value("UNAVAILABLE"))
      .andExpect(jsonPath("$.data.totalKrw").doesNotExist()).andExpect(jsonPath("$.data.monthlyKrw").doesNotExist());
    mvc.perform(publicGet("/api/v1/me/qa-transfer").session(session)).andExpect(status().isOk())
      .andExpect(jsonPath("$.data.available").value(false)).andExpect(jsonPath("$.data.accountIds").isEmpty());
    mvc.perform(publicPost(profile).session(session).cookie(csrf).header("X-ORIPA-CSRF",csrf.getValue())
      .content(json.writeValueAsString(obj("participating",false)))).andExpect(status().isOk())
      .andExpect(jsonPath("$.data.participating").value(false)).andExpect(jsonPath("$.data.nickname").doesNotExist());
  }
}