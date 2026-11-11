package local.oripa;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.*;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes=ImageAssetCacheTest.Web.class)
class ImageAssetCacheTest {
 @Configuration @EnableWebMvc @EnableWebSecurity
 @Import({SecurityConfig.class,ImageAssetsConfiguration.class})
 static class Web implements WebMvcConfigurer {
  @Bean ObjectMapper json(){return new ObjectMapper();}
  @Bean AuthService auth(){return mock(AuthService.class);}
  @Bean SessionSecurityPolicy sessions(){return new SessionSecurityPolicy(1800,43200,java.time.Clock.systemUTC());}
  @Bean RuntimePolicy policy(){return new RuntimePolicy(new MockEnvironment().withProperty("oripa.runtime","RAILWAY_MOCK").withProperty("oripa.allowed-origin","https://oripa-test.up.railway.app").withProperty("oripa.cookie-secure","true").withProperty("server.servlet.session.cookie.secure","true"));}
  // Boot's ordinary static resource handler, kept separate from optimized assets.
  @Override public void addResourceHandlers(ResourceHandlerRegistry r){r.addResourceHandler("/**").addResourceLocations("classpath:/static/");}
 }
 @Autowired WebApplicationContext context;
 MockMvc mvc;
 @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
 @Test void publicDisplayCopyIsLongCachedThroughTheActualSecurityChain()throws Exception {
  mvc.perform(get("/assets/optimized/cache-fixture.svg")).andExpect(status().isOk()).andExpect(header().string("Cache-Control",allOf(containsString("public"),containsString("max-age=31536000"),containsString("immutable")))).andExpect(content().string(containsString("<svg")));
 }
 @Test void mutableOriginalsAndProtectedAccountResponsesDoNotBecomePubliclyCached()throws Exception {
  mvc.perform(get("/assets/originals/cache-fixture.svg")).andExpect(status().isOk()).andExpect(header().string("Cache-Control",containsString("no-store")));
  mvc.perform(get("/api/v1/me/bank-links")).andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control",containsString("no-store")));
 }
 @Test void missingOptimizedFilesAreNotCachedForAYear()throws Exception {
  mvc.perform(get("/assets/optimized/missing.webp")).andExpect(status().isNotFound()).andExpect(header().string("Cache-Control",containsString("no-store")));
 }
}
