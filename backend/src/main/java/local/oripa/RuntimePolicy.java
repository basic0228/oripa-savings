package local.oripa;

import java.net.URI;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** LOCAL is unchanged. RAILWAY_MOCK is an explicit HTTPS, same-origin, Mock-only deployment. */
@Component
final class RuntimePolicy {
  final boolean publicMode, secureCookies, catalogPublished, importedPacksEnabled, importedCardsEnabled;
  final String origin, publicHost;
  final List<String> publicOrigins;
  RuntimePolicy(Environment e){
    String mode=e.getProperty("oripa.runtime","LOCAL");
    if(!mode.equals("LOCAL")&&!mode.equals("RAILWAY_MOCK"))throw new IllegalStateException("Unsupported ORIPA runtime");
    catalogPublished=e.getProperty("oripa.catalog-published",Boolean.class,false);
    publicMode=mode.equals("RAILWAY_MOCK");
    // Imported packs are temporarily hidden in production; keep existing local fixtures usable.
    importedCardsEnabled=e.getProperty("oripa.imported-cards-enabled",Boolean.class,!publicMode);
    importedPacksEnabled=importedCardsEnabled&&e.getProperty("oripa.imported-packs-enabled",Boolean.class,!publicMode);
    origin=e.getProperty("oripa.allowed-origin","http://127.0.0.1:5176");
    secureCookies=e.getProperty("oripa.cookie-secure",Boolean.class,false);
    if(publicMode){
      URI uri;try{uri=URI.create(origin);}catch(Exception ignored){throw new IllegalStateException("Explicit HTTPS Railway origin required");}
      if(!"https".equals(uri.getScheme())||uri.getHost()==null||!uri.getHost().matches("[a-z0-9-]+\\.up\\.railway\\.app")||uri.getUserInfo()!=null||uri.getRawQuery()!=null||uri.getFragment()!=null||!uri.getPath().isEmpty()||(uri.getPort()!=-1&&uri.getPort()!=443))throw new IllegalStateException("Explicit HTTPS Railway origin required");
      if(!secureCookies||!e.getProperty("server.servlet.session.cookie.secure",Boolean.class,false))throw new IllegalStateException("Secure session and CSRF cookies required");
      publicHost=uri.getHost();
      // Only the approved production deployment gains the verified custom domain.
      publicOrigins=publicHost.equals("oripa-app-production.up.railway.app")
          ? List.of(origin,"https://bitstobinder.com") : List.of(origin);
    }else { publicHost=null; publicOrigins=List.of(); }
  }
  boolean allowsPublicHost(String host){
    return host!=null&&publicOrigins.stream().map(URI::create).anyMatch(uri->host.equalsIgnoreCase(uri.getHost())||host.equalsIgnoreCase(uri.getHost()+":443"));
  }
}