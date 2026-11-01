package local.oripa;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.runtime=RAILWAY_MOCK","oripa.allowed-origin=https://oripa-test.up.railway.app","oripa.cookie-secure=true","server.servlet.session.cookie.secure=true","oripa.worker-enabled=false","oripa.catalog-published=true"})
@AutoConfigureMockMvc(print=MockMvcPrint.NONE)
class PublishedCatalogPostgresTest {
 @Autowired MockMvc mvc;
 @Test void explicitPublicationAllowsReadOnlyCatalogAndOnlyImageOrigins()throws Exception{
  mvc.perform(get("/api/v1/catalog/cards?limit=1").secure(true).header("Host","oripa-test.up.railway.app"))
   .andExpect(status().isOk()).andExpect(jsonPath("$.meta.realMoneyMoved").value(false))
   .andExpect(header().string("Content-Security-Policy",containsString("img-src 'self' data: https://cards.image.pokemonkorea.co.kr")))
   .andExpect(header().string("Content-Security-Policy",containsString("connect-src 'self'; object-src 'none'")));
  mvc.perform(get("/api/v1/me/collection").secure(true).header("Host","oripa-test.up.railway.app")).andExpect(status().isUnauthorized());
 }
}
