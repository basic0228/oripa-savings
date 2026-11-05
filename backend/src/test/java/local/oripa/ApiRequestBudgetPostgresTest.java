package local.oripa;
import java.io.*;import java.net.*;import java.net.http.*;import java.nio.charset.StandardCharsets;import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;import org.junit.jupiter.api.*;import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;import org.springframework.boot.test.context.SpringBootTest;import org.springframework.boot.test.web.client.TestRestTemplate;import org.springframework.jdbc.core.JdbcTemplate;import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false"})
class ApiRequestBudgetPostgresTest {
 @Autowired TestRestTemplate http;@Autowired ObjectMapper json;@Autowired JdbcTemplate jdbc;
 HttpResponse<String> send(byte[] bytes,boolean chunked)throws Exception{
  var publisher=chunked?HttpRequest.BodyPublishers.ofInputStream(()->new ByteArrayInputStream(bytes)):HttpRequest.BodyPublishers.ofByteArray(bytes);
  return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(http.getRootUri()+"/api/v1/auth/register")).header("Content-Type","application/json").POST(publisher).build(),HttpResponse.BodyHandlers.ofString());
 }
 @Test void declaredAndChunkedOversizeBodiesAreRejectedBeforeParsingOrAnySignup()throws Exception{
  long count=jdbc.queryForObject("SELECT count(*) FROM app_user",Long.class);byte[] bytes=("{\"email\":\""+"redaction-probe".repeat(2600)+"\"}").getBytes(StandardCharsets.UTF_8);
  for(boolean chunked:new boolean[]{false,true}){var r=send(bytes,chunked);assertEquals(413,r.statusCode());Map<?,?> body=json.readValue(r.body(),Map.class);assertEquals("REQUEST_TOO_LARGE",((Map<?,?>)body.get("error")).get("code"));assertFalse(r.body().contains("redaction-probe"));assertTrue(r.headers().firstValue("X-Request-Id").isPresent());}
  assertEquals(count,jdbc.queryForObject("SELECT count(*) FROM app_user",Long.class));
 }
 @Test void limitUsesUtf8BytesAndDoesNotReplaceNormalCsrfOrValidSignup()throws Exception{
  byte[] bytes=("{\"email\":\""+"가".repeat(11000)+"\"}").getBytes(StandardCharsets.UTF_8);assertEquals(413,send(bytes,true).statusCode());
  var c=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();assertEquals(201,c.register(email,password,"요청검수").status());
  assertEquals(403,c.call("/auth/login",Map.of("email",email,"password",password),false).status());assertEquals(200,c.login(email,password).status());
 }
}
