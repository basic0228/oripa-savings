package local.oripa;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class CustomDomainBoundaryTest {
  static final String OLD="https://oripa-app-production.up.railway.app";
  static final String CUSTOM="https://bitstobinder.com";
  RuntimePolicy policy(String origin){
    return new RuntimePolicy(new MockEnvironment().withProperty("oripa.runtime","RAILWAY_MOCK")
      .withProperty("oripa.allowed-origin",origin).withProperty("oripa.cookie-secure","true")
      .withProperty("server.servlet.session.cookie.secure","true"));
  }
  int request(String host,String origin,boolean secure)throws Exception{
    var req=new MockHttpServletRequest("GET","/api/v1/packs");
    req.setSecure(secure);if(host!=null)req.addHeader("Host",host);if(origin!=null)req.addHeader("Origin",origin);
    var res=new MockHttpServletResponse();
    new LocalBoundary(new ObjectMapper(),policy(OLD)).doFilter(req,res,(a,b)->((jakarta.servlet.http.HttpServletResponse)b).setStatus(204));
    return res.getStatus();
  }
  @Test void onlyApprovedProductionGetsAlias(){
    assertEquals(java.util.List.of(OLD,CUSTOM),policy(OLD).publicOrigins);
    assertEquals(java.util.List.of("https://oripa-test.up.railway.app"),policy("https://oripa-test.up.railway.app").publicOrigins);
    assertThrows(IllegalStateException.class,()->policy("https://attacker.example"));
  }
  @Test void bothHostsAndExactOriginsWork()throws Exception{
    for(String host:java.util.List.of("bitstobinder.com","bitstobinder.com:443","oripa-app-production.up.railway.app"))
      for(String origin:new String[]{null,CUSTOM,OLD})assertEquals(204,request(host,origin,true));
  }
  @Test void foreignHostOriginAndHttpRemainDenied()throws Exception{
    for(String host:new String[]{null,"evil.example","bitstobinder.com.evil.example","www.bitstobinder.com","bitstobinder.com:80"})
      assertEquals(403,request(host,CUSTOM,true));
    for(String origin:java.util.List.of("null","http://bitstobinder.com","https://bitstobinder.com.evil.example","https://bitstobinder.com/","https://evil.example"))
      assertEquals(403,request("bitstobinder.com",origin,true));
    assertEquals(403,request("bitstobinder.com",CUSTOM,false));
  }
}
