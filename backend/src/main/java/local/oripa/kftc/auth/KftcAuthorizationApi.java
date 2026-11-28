package local.oripa.kftc.auth;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;
import local.oripa.kftc.common.*;
import local.oripa.kftc.config.KftcSettings;

/** KFTC user API v3.3.6 section 2.1.1: interactive registration; transfer consent is opt-in for the fixed simulator. */
public final class KftcAuthorizationApi {
    private final KftcSettings settings;
    public KftcAuthorizationApi(KftcSettings settings) { this.settings=settings; }
    public URI prepare(URI callback,String state,Set<String> scopes) {
        KftcValues.pattern(state,"[A-Za-z0-9_-]{32}");
        if(scopes==null||!(scopes.equals(Set.of("login","inquiry"))||(settings.sandboxConsentEnabled()||settings.sandboxTransfersEnabled())&&scopes.equals(Set.of("login","inquiry","transfer"))))throw KftcFailure.invalidRequest();
        Map<String,String> fields=new LinkedHashMap<>();fields.put("response_type","code");
        fields.put("client_id",settings.clientId().reveal());fields.put("redirect_uri",KftcValues.callback(callback));
        fields.put("scope",scopes.contains("transfer")?"login inquiry transfer":"login inquiry");fields.put("state",state);fields.put("auth_type","0");fields.put("register_info","A");fields.put("lang","kor");
        String query=fields.entrySet().stream().map(e->encode(e.getKey())+"="+encode(e.getValue())).collect(Collectors.joining("&"));
        return URI.create("https://testapi.openbanking.or.kr"+KftcOperation.AUTHORIZE.path()+"?"+query);
    }
    public URI authorize(URI callback,String state,Set<String> scopes) {
        KftcOperation.AUTHORIZE.requireExecutableContract();return prepare(callback,state,scopes);
    }
    private static String encode(String value) { return URLEncoder.encode(value,StandardCharsets.UTF_8); }
}
