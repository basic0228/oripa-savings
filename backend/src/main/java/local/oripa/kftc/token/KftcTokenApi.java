package local.oripa.kftc.token;

import java.net.URI;
import java.time.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.config.KftcSettings;
import local.oripa.kftc.http.*;

/** KFTC user API v3.3.6 section 2.1.2. Tokens remain server-side. */
public final class KftcTokenApi {
    private final KftcSettings settings;
    private final KftcTransport transport;
    private SecretValue institutionToken;private Instant institutionExpires=Instant.EPOCH;
    public KftcTokenApi(KftcSettings settings,KftcTransport transport) { this.settings=settings;this.transport=transport; }
    public KftcRequest prepareExchange(SecretValue code,URI callback) {
        var fields=credentials();fields.put("grant_type","authorization_code");fields.put("code",code.reveal());
        fields.put("redirect_uri",KftcValues.callback(callback));return KftcRequest.form(KftcOperation.TOKEN,fields);
    }
    public KftcRequest prepareRefresh(SecretValue refreshToken) {
        var fields=credentials();fields.put("grant_type","refresh_token");fields.put("refresh_token",refreshToken.reveal());
        return KftcRequest.form(KftcOperation.TOKEN,fields);
    }
    private Map<String,Object> credentials() {
        var fields=new LinkedHashMap<String,Object>();fields.put("client_id",settings.clientId().reveal());
        fields.put("client_secret",settings.clientSecret().reveal());return fields;
    }
    public synchronized SecretValue institution() {
        if(!settings.sandboxTransfersReady())throw new KftcFailure(KftcFailure.Reason.DISABLED);
        if(institutionToken!=null&&institutionExpires.isAfter(Instant.now().plusSeconds(30)))return institutionToken;
        var fields=credentials();fields.put("grant_type","client_credentials");fields.put("scope","oob");
        JsonNode body=transport.send(KftcRequest.form(KftcOperation.TOKEN,fields));
        if(body==null||body.has("error")||!"Bearer".equalsIgnoreCase(KftcResponses.text(body,"token_type",20))||!"oob".equals(KftcResponses.text(body,"scope",200)))throw KftcFailure.invalidResponse();
        KftcResponses.matches(body,"client_use_code",settings.transactionPrefix().substring(0,10));
        String duration=body.path("expires_in").asText();if(!duration.matches("[0-9]{1,9}")||Long.parseLong(duration)<1||Long.parseLong(duration)>31536000)throw KftcFailure.invalidResponse();
        institutionToken=SecretValue.of(KftcResponses.text(body,"access_token",400));institutionExpires=Instant.now().plusSeconds(Long.parseLong(duration));return institutionToken;
    }
    public Tokens exchange(SecretValue code,URI callback,Instant now) {
        KftcOperation.TOKEN.requireExecutableContract();return decode(transport.send(prepareExchange(code,callback)),now);
    }
    public Tokens refresh(SecretValue refreshToken,Instant now) {
        KftcOperation.TOKEN.requireExecutableContract();return decode(transport.send(prepareRefresh(refreshToken)),now);
    }
    public static Tokens decode(JsonNode body,Instant now) {
        try {
            if(body==null||!body.isObject()||body.has("error")||now==null)throw KftcFailure.invalidResponse();
            if(!"Bearer".equalsIgnoreCase(KftcResponses.text(body,"token_type",20)))throw KftcFailure.invalidResponse();
            JsonNode duration=body.get("expires_in");
            if(duration==null||(!duration.isIntegralNumber()&&!duration.isTextual())||!duration.asText().matches("[0-9]{1,9}"))throw KftcFailure.invalidResponse();
            long seconds=Long.parseLong(duration.asText());if(seconds<1||seconds>31536000)throw KftcFailure.invalidResponse();
            var access=SecretValue.of(KftcResponses.text(body,"access_token",400));
            var refresh=body.hasNonNull("refresh_token")?SecretValue.of(KftcResponses.text(body,"refresh_token",400)):null;
            String subject=KftcResponses.text(body,"user_seq_no",10);KftcValues.pattern(subject,"[A-Za-z0-9]{10}");
            String scope=KftcResponses.optionalText(body,"scope",200);
            Set<String> scopes=scope.isBlank()?Set.of():Set.copyOf(Arrays.asList(scope.split(" +")));
            return new Tokens(access,refresh,now.plusSeconds(seconds),scopes,SecretValue.of(subject));
        } catch(KftcFailure|DateTimeException|NumberFormatException e) { throw KftcFailure.invalidResponse(); }
    }
    public record Tokens(SecretValue accessToken,SecretValue refreshToken,Instant expiresAt,Set<String> scopes,SecretValue subject) {
        public Tokens { scopes=Set.copyOf(scopes); }
        @Override public String toString() { return "KftcTokens[REDACTED]"; }
    }
}
