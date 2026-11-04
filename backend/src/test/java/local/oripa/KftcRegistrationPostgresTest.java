package local.oripa;

import java.net.*;import java.net.http.*;import java.util.*;import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;import org.springframework.boot.test.context.*;import org.springframework.boot.test.web.client.TestRestTemplate;import org.springframework.context.annotation.*;import org.springframework.jdbc.core.JdbcTemplate;
import com.fasterxml.jackson.databind.*;import local.oripa.kftc.http.*;import local.oripa.kftc.common.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","ORIPA_BANK_LINK_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","ORIPA_KFTC_ENVIRONMENT=SANDBOX","ORIPA_KFTC_BANK_LINK_ENABLED=true","ORIPA_KFTC_CLIENT_ID=registration-fixture","ORIPA_KFTC_CLIENT_SECRET=registration-secret","ORIPA_KFTC_BANK_TRAN_PREFIX=F123456789U"})
@Import(KftcRegistrationPostgresTest.Configuration.class)
class KftcRegistrationPostgresTest {
 @TestConfiguration static class Configuration {@Bean @Primary ProviderFixture registrationTransport(ObjectMapper json){return new ProviderFixture(json);}}
 static class ProviderFixture implements KftcTransport {
  final ObjectMapper json;final AtomicInteger tokens=new AtomicInteger(),profiles=new AtomicInteger(),cancels=new AtomicInteger();boolean linked=true,ibk;
  ProviderFixture(ObjectMapper json){this.json=json;}
  public JsonNode send(KftcRequest r){try{return switch(r.operation()){
   case TOKEN->{tokens.incrementAndGet();assertEquals("authorization_code",r.fields().get("grant_type"));yield json.readTree("{\"access_token\":\"registration-access\",\"refresh_token\":\"registration-refresh\",\"token_type\":\"Bearer\",\"expires_in\":3600,\"scope\":\"login inquiry\",\"user_seq_no\":\"1000000199\"}");}
   case ACCOUNT_LIST->{profiles.incrementAndGet();assertEquals("1000000199",r.fields().get("user_seq_no"));var rows=new ArrayList<Map<String,String>>();if(linked)rows.add(Map.of("fintech_use_num","123456789012345678901234","bank_code_std","004","bank_name","검수은행","account_alias","생활계좌","account_num_masked","1234-****","inquiry_agree_yn","Y"));if(ibk)rows.add(Map.of("fintech_use_num","123456789012345678901235","bank_code_std","003","bank_name","IBK기업은행","account_alias","기업 일반","account_num_masked","****5678","inquiry_agree_yn","Y"));yield json.valueToTree(Map.of("rsp_code","A0000","user_seq_no","1000000199","res_cnt",String.valueOf(rows.size()),"res_list",rows));}
   case ACCOUNT_UNLINK->{cancels.incrementAndGet();assertEquals("inquiry",r.fields().get("scope"));String reference=r.fields().get("fintech_use_num").toString();if(reference.equals("123456789012345678901234"))linked=false;else if(reference.equals("123456789012345678901235"))ibk=false;else throw new AssertionError("Unexpected account cancellation");yield json.valueToTree(Map.of("rsp_code","A0000","bank_rsp_code","000","bank_tran_id",r.fields().get("bank_tran_id")));}
   default->throw new AssertionError("Unexpected bank operation");};}catch(com.fasterxml.jackson.core.JacksonException e){throw new AssertionError(e);}}
 }
 @Autowired TestRestTemplate http;@Autowired ObjectMapper json;@Autowired JdbcTemplate jdbc;@Autowired ProviderFixture provider;
 @Test void actualModulesRoundTripFromAuthenticatedStartThroughCallbackToSelectionAndRevocation()throws Exception{
  assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));AuthClient client=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();assertEquals(201,client.register(email,password,"등록검수").status());assertEquals(200,client.login(email,password).status());
  assertEquals(true,client.get("/me/bank-links").data().get("available"));var start=client.post("/me/bank-links/start",Map.of());assertEquals(200,start.status());var url=URI.create(start.data().get("authorizationUrl").toString());assertEquals("testapi.openbanking.or.kr",url.getHost());var query=new HashMap<String,String>();for(String p:url.getRawQuery().split("&")){var pair=p.split("=",2);query.put(pair[0],URLDecoder.decode(pair[1],java.nio.charset.StandardCharsets.UTF_8));}
  assertEquals("0",query.get("auth_type"));assertEquals("login inquiry",query.get("scope"));assertEquals(32,query.get("state").length());assertEquals("A",query.get("register_info"));
  var callback=client.client.send(HttpRequest.newBuilder(URI.create(http.getRootUri()+"/api/v1/bank-links/callback?state="+query.get("state")+"&code=registration-code")).GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(303,callback.statusCode());String ticket=callback.headers().firstValue("Location").orElseThrow().split("complete=")[1];
  var complete=client.post("/me/bank-links/complete",Map.of("ticket",ticket));assertEquals(200,complete.status());var account=(Map<?,?>)((List<?>)complete.data().get("accounts")).get(0);String id=account.get("id").toString();assertEquals("1234-****",account.get("mask"));assertEquals("SANDBOX",complete.data().get("environment"));
  String exposed=json.writeValueAsString(complete.json());for(String secret:List.of("registration-access","registration-refresh","1000000199","123456789012345678901234"))assertFalse(exposed.contains(secret));
  String stored=jdbc.queryForObject("select credential_cipher from bank_link_connection where provider='KFTC' and status='ACTIVE' and subject_hash=(select subject_hash from bank_link_connection where connection_id=(select connection_id from bank_link_account where account_id=?::uuid))",String.class,id);assertFalse(stored.contains("registration-access"));
  assertEquals(200,client.post("/me/bank-links/selection",Map.of("accountId",id)).status());
  jdbc.update("UPDATE bank_link_account SET account_mask_positioned=NULL,account_mask='****1234' WHERE account_id=?::uuid",id);
  var legacy=(Map<?,?>)((List<?>)client.get("/me/bank-links").data().get("accounts")).get(0);assertEquals("****",legacy.get("mask"));assertEquals(false,legacy.get("numberDisplayReady"));
  int before=provider.profiles.get();assertEquals(403,client.call("/me/bank-links/refresh",Map.of(),false).status());assertEquals(400,client.post("/me/bank-links/refresh",Map.of("accountId",id)).status());assertEquals(before,provider.profiles.get());
  var refreshed=client.post("/me/bank-links/refresh",Map.of());assertEquals(200,refreshed.status());assertEquals(id,refreshed.data().get("selectedAccountId").toString());var corrected=(Map<?,?>)((List<?>)refreshed.data().get("accounts")).get(0);assertEquals("1234-****",corrected.get("mask"));assertEquals(true,corrected.get("numberDisplayReady"));assertEquals(1,provider.tokens.get());
  provider.ibk=true;var synced=client.post("/me/bank-links/refresh",Map.of());assertEquals(200,synced.status());assertEquals(2,((List<?>)synced.data().get("accounts")).size());assertEquals(id,synced.data().get("selectedAccountId").toString());
  var ibkAccount=((List<Map<String,Object>>)synced.data().get("accounts")).stream().filter(a->"003".equals(a.get("bankCode"))).findFirst().orElseThrow();String ibkId=ibkAccount.get("id").toString();assertEquals("IBK기업은행",ibkAccount.get("bankName"));assertEquals("****5678",ibkAccount.get("mask"));
  var repeated=client.post("/me/bank-links/refresh",Map.of());assertEquals(2,((List<?>)repeated.data().get("accounts")).size());assertTrue(((List<Map<String,Object>>)repeated.data().get("accounts")).stream().anyMatch(a->ibkId.equals(a.get("id").toString())));assertEquals(1,provider.tokens.get());
  assertEquals(200,client.post("/me/bank-links/"+id+"/unlink",Map.of()).status());assertEquals(1,((List<?>)client.get("/me/bank-links").data().get("accounts")).size());assertEquals(200,client.post("/me/bank-links/"+ibkId+"/unlink",Map.of()).status());assertEquals(0,((List<?>)client.get("/me/bank-links").data().get("accounts")).size());assertEquals(1,provider.tokens.get());assertEquals(2,provider.cancels.get());
  assertNotEquals(200,client.post("/me/bank-links/complete",Map.of("ticket",ticket)).status());assertEquals(1,provider.tokens.get());
 }
}
