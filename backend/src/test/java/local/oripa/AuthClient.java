package local.oripa;
import java.net.*;
import java.net.http.*;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
final class AuthClient {
  record Reply(int status,Map<String,Object> json){Map<String,Object> data(){return (Map<String,Object>)json.get("data");}String code(){return (String)((Map<?,?>)json.getOrDefault("error",Map.of())).get("code");}}
  final String root;final ObjectMapper json;final CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);final HttpClient client;
  String sessionCookieAttributes="";
  AuthClient(String root,ObjectMapper json){this.root=root;this.json=json;client=HttpClient.newBuilder().cookieHandler(cookies).build();}
  String cookie(String name){return cookies.getCookieStore().getCookies().stream().filter(c->c.getName().equals(name)&&!c.hasExpired()).map(HttpCookie::getValue).findFirst().orElse("");}
  Reply call(String path,Object body,boolean csrf)throws Exception{
    var b=HttpRequest.newBuilder(URI.create(root+"/api/v1"+path));
    if(body==null)b.GET();else{b.header("Content-Type","application/json");if(csrf)b.header("X-ORIPA-CSRF",cookie("ORIPA_XSRF"));b.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));}
    var r=client.send(b.build(),HttpResponse.BodyHandlers.ofString());
    for(String value:r.headers().allValues("set-cookie"))if(value.startsWith("ORIPA_SESSION="))sessionCookieAttributes=value.replaceFirst("=[^;]*","=<redacted>");
    return new Reply(r.statusCode(),json.readValue(r.body(),Map.class));
  }
  Reply get(String path)throws Exception{return call(path,null,true);}
  Reply post(String path,Object body)throws Exception{return call(path,body,true);}
  void fresh()throws Exception{get("/auth/session");}
  Reply register(String email,String password,String nickname)throws Exception{fresh();return post("/auth/register",Api.obj("email",email,"password",password,"nickname",nickname));}
  Reply login(String email,String password)throws Exception{fresh();Reply r=post("/auth/login",Api.obj("email",email,"password",password));fresh();return r;}
  static String password(){return UUID.randomUUID().toString()+"!aA9";}
  static String email(){return "fixture-"+UUID.randomUUID()+"@example.invalid";}
}
