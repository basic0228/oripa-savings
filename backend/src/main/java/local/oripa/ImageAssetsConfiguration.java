package local.oripa;

import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Content-addressed, public display copies only. API and mutable originals retain their policies. */
@Configuration(proxyBeanMethods=false)
class ImageAssetsConfiguration implements WebMvcConfigurer {
 @Override public void addResourceHandlers(ResourceHandlerRegistry registry){
  registry.addResourceHandler("/assets/optimized/**")
   .addResourceLocations("classpath:/static/assets/optimized/")
   .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
 }
}
