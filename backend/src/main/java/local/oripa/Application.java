package local.oripa;

import java.net.URI;
import java.util.Set;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.env.Environment;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class Application {
  public static void main(String[] args) {
    SpringApplication app = new SpringApplication(Application.class);
    app.addInitializers(ctx -> guard(ctx.getEnvironment()));
    app.run(args);
  }
  static void guard(Environment e) {
    if (!"MOCK".equals(e.getProperty("oripa.finance-provider", "MOCK")) ||
        !"false".equals(e.getProperty("oripa.allow-live-transfers", "false")) ||
        e.containsProperty("FINANCE_API_BASE_URL") || e.containsProperty("FINANCE_CREDENTIAL_REF") || e.containsProperty("FINANCE_API_KEY"))
      throw new IllegalStateException("LIVE_DISABLED: only the in-process MOCK provider is supported");
    RuntimePolicy policy=new RuntimePolicy(e);
    String url=e.getProperty("spring.datasource.url","");
    URI uri;try{uri=URI.create(url.replaceFirst("^jdbc:",""));}catch(Exception ignored){throw new IllegalStateException("Invalid database configuration");}
    if(uri.getUserInfo()!=null||uri.getFragment()!=null||!"postgresql".equals(uri.getScheme()))throw new IllegalStateException("Dedicated Mock database required");
    if(policy.publicMode){
      if(!"0.0.0.0".equals(e.getProperty("server.address"))||uri.getHost()==null||!uri.getHost().endsWith(".railway.internal")||!"/oripa_mock_public".equals(uri.getPath())||!"sslmode=require".equals(uri.getQuery()))throw new IllegalStateException("Dedicated private Railway Mock database required");
    }else if(!"127.0.0.1".equals(e.getProperty("server.address","127.0.0.1"))||!Set.of("127.0.0.1","localhost").contains(uri.getHost())||uri.getQuery()!=null||!Set.of("/oripa_mock_dev","/oripa_mock_test").contains(uri.getPath()))throw new IllegalStateException("LOCAL_ONLY: dedicated local ORIPA database required");
    if (e.getProperty("spring.datasource.password", "").isBlank())
      throw new IllegalStateException("ORIPA_DB_PASSWORD required; never stored in source");
  }
}
