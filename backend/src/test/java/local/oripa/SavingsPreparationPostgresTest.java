package local.oripa;

import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false"})
class SavingsPreparationPostgresTest {
 @Autowired Db db;@Autowired TestRestTemplate http;@Autowired ObjectMapper json;@Autowired JdbcTemplate jdbc;
 AuthClient client;List<Map<String,Object>> accounts;
 AuthClient member()throws Exception{var c=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();assertEquals(201,c.register(email,password,"준비검수").status());assertEquals(200,c.login(email,password).status());return c;}
 @BeforeEach void setup()throws Exception{client=member();accounts=(List<Map<String,Object>>)client.get("/me/accounts").json().get("data");}
 Map<String,Object> request(){return Api.obj("packId","30000000-0000-4000-8000-000000000001","packVersionId","20000000-0000-4000-8000-000000000001","sourceAccountId",accounts.stream().filter(a->"SOURCE".equals(a.get("role"))).findFirst().orElseThrow().get("id"),"targetAccountId",accounts.stream().filter(a->"TARGET".equals(a.get("role"))&&"ELIGIBLE".equals(a.get("depositCapability"))).findFirst().orElseThrow().get("id"),"clientRequestId",UUID.randomUUID());}
 UUID opening()throws Exception{var r=client.post("/openings",request());assertEquals(202,r.status());return UUID.fromString(((Map<?,?>)r.data().get("opening")).get("id").toString());}
 @Test void authenticationIsRequired()throws Exception{assertEquals(401,new AuthClient(http.getRootUri(),json).get("/me/savings-preparation").status());}
 @Test void oneSnapshotContainsOnlyOwnedAccountsAndTheCurrentActiveOpening()throws Exception{
  UUID id=opening();var other=member();var result=client.get("/me/savings-preparation");assertEquals(200,result.status());assertEquals(accounts,result.data().get("accounts"));var pending=(Map<?,?>)result.data().get("pending");assertEquals(id.toString(),((Map<?,?>)pending.get("opening")).get("id"));
  assertNull(other.get("/me/savings-preparation").data().get("pending"));assertFalse(other.get("/me/savings-preparation").json().toString().contains(id.toString()));
  assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM opening WHERE opening_id=?",Integer.class,id));assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM provider_outbox WHERE opening_id=?",Integer.class,id));
 }
 @Test void terminalHistoryIsNotReturnedAndReadDoesNotCreateAnotherOpening()throws Exception{
  UUID id=opening();db.tx(()->{jdbc.update("UPDATE transfer SET status='FAILED' WHERE opening_id=?",id);jdbc.update("UPDATE opening SET status='FAILED' WHERE opening_id=?",id);return null;});var result=client.get("/me/savings-preparation");assertEquals(200,result.status());assertNull(result.data().get("pending"));assertFalse(result.data().containsKey("collection"));assertFalse(result.data().containsKey("history"));assertFalse(result.data().containsKey("packs"));assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM card_grant WHERE opening_id=?",Integer.class,id));
 }
}
