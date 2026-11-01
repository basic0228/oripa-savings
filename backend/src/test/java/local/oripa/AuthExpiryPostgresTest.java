package local.oripa;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.session-idle-seconds=3"})
class AuthExpiryPostgresTest {
 @Autowired TestRestTemplate http;@Autowired com.fasterxml.jackson.databind.ObjectMapper json;
 @Test void realIdleExpiryAndReloginKeepSameOwner()throws Exception{
  AuthClient c=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();assertEquals(201,c.register(email,password,"만료검수").status());assertEquals(200,c.login(email,password).status());Object id=((Map<?,?>)c.get("/auth/session").data().get("member")).get("id");Thread.sleep(4200);assertEquals(401,c.get("/me/accounts").status());assertEquals(200,c.login(email,password).status());assertEquals(id,((Map<?,?>)c.get("/auth/session").data().get("member")).get("id"));
 }
}
