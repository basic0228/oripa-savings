package local.oripa;

import java.util.*;
import java.util.concurrent.*;
import java.net.*;
import java.net.http.*;
import javax.sql.DataSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static local.oripa.Api.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false","oripa.poll-delay-ms=0","oripa.grant-retry-ms=20","oripa.session-idle-seconds=3"})
@org.junit.jupiter.api.extension.ExtendWith(OutboxIsolation.class)
class AuthPostgresTest {
  @Autowired DataSource source;@Autowired TestRestTemplate http;@Autowired ObjectMapper json;@Autowired Db db;@Autowired OutboxWorker worker;@Autowired PasswordEncoder encoder;
  @BeforeEach void database()throws Exception{try(var c=source.getConnection()){assertEquals("PostgreSQL",c.getMetaData().getDatabaseProductName());assertEquals("oripa_mock_test",c.getCatalog());}}
  static class Fixture {AuthClient client;String email,password,id;}
  Fixture member()throws Exception{Fixture f=new Fixture();f.client=new AuthClient(http.getRootUri(),json);f.email=AuthClient.email();f.password=AuthClient.password();var signup=f.client.register(f.email,f.password,"검수회원");assertEquals(201,signup.status());f.id=signup.data().get("id").toString();assertEquals(200,f.client.login(f.email,f.password).status());return f;}
  List<Map<String,Object>> accounts(Fixture f)throws Exception{return (List<Map<String,Object>>)f.client.get("/me/accounts").json().get("data");}
  Map<String,Object> request(Fixture f,UUID key)throws Exception{var a=accounts(f);return obj("packId","30000000-0000-4000-8000-000000000001","packVersionId","20000000-0000-4000-8000-000000000001","sourceAccountId",a.stream().filter(x->x.get("role").equals("SOURCE")).findFirst().orElseThrow().get("id"),"targetAccountId",a.stream().filter(x->x.get("role").equals("TARGET")&&x.get("depositCapability").equals("ELIGIBLE")).findFirst().orElseThrow().get("id"),"clientRequestId",key);}
  List<Map<String,Object>> items(AuthClient.Reply r){assertEquals(200,r.status());return (List<Map<String,Object>>)r.data().get("items");}
  void drain(){for(int i=0;i<50;i++){var j=worker.claim();if(j==null)return;worker.run(j);}}
  @Test void canonicalUniqueEmailHashAndNoLegacyInheritance()throws Exception{
    String email=AuthClient.email(),password=AuthClient.password();AuthClient c=new AuthClient(http.getRootUri(),json);
    var registered=c.register("  "+email.toUpperCase(Locale.ROOT)+"  ",password,"새 회원");assertEquals(201,registered.status());assertEquals(email,registered.data().get("email"));assertEquals(false,registered.data().get("emailVerified"));
    assertFalse(json.writeValueAsString(registered.json()).contains(password));assertFalse(registered.data().containsKey("password_hash"));
    var row=db.one("memberByEmail",obj("email",email));String hash=str(row,"password_hash");assertTrue(hash.startsWith("$2"));assertTrue(encoder.matches(password,hash));assertFalse(hash.equals(password));
    assertEquals(409,new AuthClient(http.getRootUri(),json).register(email,password,"다른회원").status());assertEquals(200,c.login(email,password).status());
    Fixture f=new Fixture();f.client=c;assertEquals(3,accounts(f).size());assertFalse(accounts(f).stream().anyMatch(a->a.get("id").toString().startsWith("40000000-")));
    assertEquals(0,items(c.get("/me/transfers")).size());assertEquals(0,items(c.get("/me/collection")).size());
  }
  @Test void sessionFixationCookieAttributesAndLogoutInvalidation()throws Exception{
    AuthClient c=new AuthClient(http.getRootUri(),json);String email=AuthClient.email(),password=AuthClient.password();assertEquals(201,c.register(email,password,"세션회원").status());c.fresh();String before=c.cookie("ORIPA_SESSION");assertFalse(before.isEmpty());
    assertEquals(200,c.login(email,password).status());String active=c.cookie("ORIPA_SESSION");assertTrue(!active.equals(before));assertTrue(c.sessionCookieAttributes.contains("HttpOnly"));assertTrue(c.sessionCookieAttributes.contains("SameSite=Strict"));assertTrue(c.sessionCookieAttributes.contains("Path=/api"));
    assertEquals(200,c.post("/auth/logout",Map.of()).status());assertEquals(401,c.get("/me/accounts").status());
    var replay=HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(http.getRootUri()+"/api/v1/me/accounts")).header("Cookie","ORIPA_SESSION="+active).GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(401,replay.statusCode());
  }
  @Test void csrfRequiredUnknownFieldsAndLegacyHeaderCannotAuthenticate()throws Exception{
    Fixture f=member();assertEquals(403,f.client.call("/mock/scenario",obj("fixtureEventCode","SUCCESS"),false).status());
    var input=request(f,UUID.randomUUID());input.put("userId",UUID.randomUUID());assertEquals(400,f.client.post("/openings",input).status());
    var anonymous=HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(http.getRootUri()+"/api/v1/me/accounts")).header("X-Oripa-Demo","local-only").GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(401,anonymous.statusCode());
    var origin=HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(http.getRootUri()+"/api/v1/packs")).header("Origin","https://untrusted.example").GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(403,origin.statusCode());
  }
  @Test void twoOwnersIdorSameKeyAndWorkerStayIsolated()throws Exception{
    Fixture a=member(),b=member();UUID key=UUID.randomUUID();var ar=request(a,key);var br=request(b,key);
    var bad=new LinkedHashMap<>(ar);bad.put("sourceAccountId",br.get("sourceAccountId"));assertEquals(404,a.client.post("/openings",bad).status());
    assertEquals(404,a.client.post("/me/accounts",obj("fixtureAccountId",br.get("sourceAccountId"),"role","SOURCE")).status());
    a.client.post("/mock/scenario",obj("fixtureEventCode","UNKNOWN"));b.client.post("/mock/scenario",obj("fixtureEventCode","SUCCESS"));
    ExecutorService pool=Executors.newFixedThreadPool(10);String aid;
    try{List<Future<AuthClient.Reply>> results=new ArrayList<>();for(int i=0;i<10;i++)results.add(pool.submit(()->a.client.post("/openings",ar)));Set<String> ids=new HashSet<>();int created=0;for(var future:results){var r=future.get(15,TimeUnit.SECONDS);assertTrue(r.status()==200||r.status()==202);if(r.status()==202)created++;ids.add(r.data().get("openingId").toString());}assertEquals(1,ids.size());assertEquals(1,created);aid=ids.iterator().next();}finally{pool.shutdownNow();}
    var bo=b.client.post("/openings",br);assertEquals(202,bo.status());String bid=bo.data().get("openingId").toString();assertFalse(aid.equals(bid));drain();
    assertEquals("UNKNOWN",a.client.get("/openings/"+aid).data().get("openingStatus"));assertEquals("GRANTED",b.client.get("/openings/"+bid).data().get("openingStatus"));
    for(String suffix:List.of("","/result"))assertEquals(404,b.client.get("/openings/"+aid+suffix).status());
    assertEquals(404,b.client.post("/openings/"+aid+"/revealed",Map.of()).status());assertEquals(404,b.client.post("/mock/openings/"+aid+"/events",obj("fixtureEventCode","SUCCESS")).status());assertEquals(404,b.client.get("/mock/openings/"+aid+"/diagnostics").status());
    assertEquals(0,items(a.client.get("/me/collection")).size());assertEquals(1,items(b.client.get("/me/collection")).size());
    assertEquals(aid,items(a.client.get("/me/transfers?userId="+b.id)).get(0).get("openingId").toString());assertEquals(bid,items(b.client.get("/me/transfers")).get(0).get("openingId").toString());
    assertEquals(200,a.client.post("/mock/openings/"+aid+"/events",obj("fixtureEventCode","SUCCESS")).status());drain();
    var ad=a.client.get("/mock/openings/"+aid+"/diagnostics").data();assertEquals(1,((Number)ad.get("provider_submissions")).intValue());assertEquals(1,((Number)ad.get("grants")).intValue());
    assertEquals(200,a.client.post("/auth/logout",Map.of()).status());assertEquals(b.id,b.client.get("/auth/session").data().get("member") instanceof Map<?,?> m?m.get("id").toString():null);
  }
  @Test void idleSessionExpiresAndReloginKeepsMember()throws Exception{Fixture f=member();Thread.sleep(4200);assertEquals(401,f.client.get("/me/accounts").status());assertEquals(200,f.client.login(f.email,f.password).status());assertEquals(f.id,((Map<?,?>)f.client.get("/auth/session").data().get("member")).get("id").toString());}
  @Test void loginFailuresAreGenericAndRateLimited()throws Exception{
    AuthClient c=new AuthClient(http.getRootUri(),json);String email=AuthClient.email();c.fresh();
    for(int i=0;i<5;i++){var r=c.post("/auth/login",obj("email",email,"password",AuthClient.password()));assertEquals(401,r.status());assertEquals("INVALID_CREDENTIALS",r.code());}
    assertEquals(429,c.post("/auth/login",obj("email",email,"password",AuthClient.password())).status());
  }
  @Test void anonymousCatalogIsPublicButEveryPersonalGetRemainsProtected()throws Exception{
    AuthClient c=new AuthClient(http.getRootUri(),json);c.fresh();
    assertEquals(200,c.get("/packs").status());assertEquals(200,c.get("/packs/30000000-0000-4000-8000-000000000001").status());
    for(String p:List.of("/me/accounts","/me/transfers","/me/collection","/openings/60000000-0000-4000-8000-000000000001","/openings/60000000-0000-4000-8000-000000000001/result","/mock/openings/60000000-0000-4000-8000-000000000001/diagnostics","/packs/30000000-0000-4000-8000-000000000001/transfer-preview?sourceAccountId=40000000-0000-4000-8000-000000000001&targetAccountId=40000000-0000-4000-8000-000000000002"))assertEquals(401,c.get(p).status(),p);
    assertEquals(401,c.post("/openings",Map.of()).status());assertEquals(401,c.post("/mock/openings/60000000-0000-4000-8000-000000000001/events",obj("fixtureEventCode","RETURNED")).status());
  }

}
