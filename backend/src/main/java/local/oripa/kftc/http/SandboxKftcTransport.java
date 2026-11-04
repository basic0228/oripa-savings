package local.oripa.kftc.http;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import java.util.stream.Collectors;
import com.fasterxml.jackson.databind.*;
import local.oripa.kftc.common.*;
import local.oripa.kftc.config.KftcSettings;

/** Fixed test host, no redirect, bounded body, no retries and no request/response logging. */
public final class SandboxKftcTransport implements KftcTransport {
    private static final String ORIGIN="https://testapi.openbanking.or.kr";
    private static final int MAX_BODY=262144;
    private final KftcSettings settings;
    private final ObjectMapper json;
    private final HttpClient http;
    private final Duration deadline;
    public SandboxKftcTransport(KftcSettings settings,ObjectMapper json) {
        this(settings,json,HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build());
    }
    public SandboxKftcTransport(KftcSettings settings,ObjectMapper json,HttpClient http) {
        this(settings,json,http,Duration.ofSeconds(10));
    }
    public SandboxKftcTransport(KftcSettings settings,ObjectMapper json,HttpClient http,Duration deadline) {
        if(http.followRedirects()!=HttpClient.Redirect.NEVER)throw KftcFailure.invalidRequest();
        if(deadline==null||deadline.isNegative()||deadline.isZero()||deadline.compareTo(Duration.ofSeconds(10))>0)throw KftcFailure.invalidRequest();
        this.settings=settings;this.json=json;this.http=http;this.deadline=deadline;
    }
    public JsonNode send(KftcRequest request) {
        if(request.operation().evidence()==KftcOperation.Evidence.PUBLIC_TRANSFER||request.operation()==KftcOperation.RECIPIENT){if(!settings.sandboxTransfersReady())throw new KftcFailure(KftcFailure.Reason.TRANSFER_DISABLED);}
        else request.operation().requireExecutableContract();
        HttpRequest wire=wire(request);
        CompletableFuture<HttpResponse<byte[]>> pending=null;
        try {
            pending=http.sendAsync(wire,info->new LimitedBody());
            HttpResponse<byte[]> response=pending.get(deadline.toMillis(),TimeUnit.MILLISECONDS);
                if(response.statusCode()!=200)throw new KftcFailure(KftcFailure.Reason.HTTP_REJECTED);
                String contentType=response.headers().firstValue("Content-Type").orElse("");
                if(!contentType.split(";",2)[0].trim().equalsIgnoreCase("application/json"))throw KftcFailure.invalidResponse();
                byte[] bytes=response.body();if(bytes.length>MAX_BODY)throw KftcFailure.invalidResponse();
                JsonNode result=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
                if(result==null||!result.isObject())throw KftcFailure.invalidResponse();return result;
        } catch(TimeoutException e) { if(pending!=null)pending.cancel(true);throw new KftcFailure(KftcFailure.Reason.TIMEOUT); }
        catch(InterruptedException e) { if(pending!=null)pending.cancel(true);Thread.currentThread().interrupt();throw new KftcFailure(KftcFailure.Reason.INTERRUPTED); }
        catch(ExecutionException e) {
            if(e.getCause() instanceof KftcFailure failure)throw failure;
            if(e.getCause() instanceof HttpTimeoutException)throw new KftcFailure(KftcFailure.Reason.TIMEOUT);
            throw new KftcFailure(KftcFailure.Reason.NETWORK);
        }
        catch(com.fasterxml.jackson.core.JacksonException e) { throw KftcFailure.invalidResponse(); }
        catch(IOException e) { throw KftcFailure.invalidResponse(); }
        catch(IllegalArgumentException e) { throw KftcFailure.invalidRequest(); }
    }
    private HttpRequest wire(KftcRequest request) {
        var op=request.operation();var fields=request.fields();
        boolean management=java.util.Set.of(KftcOperation.TOKEN,KftcOperation.ACCOUNT_LIST,KftcOperation.REGISTERED_ACCOUNTS,KftcOperation.ACCOUNT_UNLINK).contains(op);
        boolean transfer=op.evidence()==KftcOperation.Evidence.PUBLIC_TRANSFER||op==KftcOperation.RECIPIENT;
        if(!(transfer?settings.sandboxTransfersReady():management?settings.bankLinksEnabled():settings.sandboxQueriesEnabled()))throw new KftcFailure(KftcFailure.Reason.DISABLED);
        var builder=HttpRequest.newBuilder().timeout(Duration.ofSeconds(10)).header("Accept","application/json");
        if(op==KftcOperation.TOKEN){
            if(request.encoding()!=KftcRequest.Encoding.FORM||request.token()!=null)throw KftcFailure.invalidRequest();
            String grant=String.valueOf(fields.get("grant_type"));
            var required=grant.equals("authorization_code")?java.util.Set.of("client_id","client_secret","grant_type","code","redirect_uri"):grant.equals("refresh_token")?java.util.Set.of("client_id","client_secret","grant_type","refresh_token"):grant.equals("client_credentials")&&settings.sandboxTransfersReady()?java.util.Set.of("client_id","client_secret","grant_type","scope"):java.util.Set.<String>of();
            if(required.isEmpty()||!fields.keySet().equals(required)||!settings.clientId().reveal().equals(fields.get("client_id"))||!settings.clientSecret().reveal().equals(fields.get("client_secret")))throw KftcFailure.invalidRequest();
            if(grant.equals("authorization_code"))KftcValues.callback(URI.create(String.valueOf(fields.get("redirect_uri"))));
            if(grant.equals("client_credentials")&&!"oob".equals(fields.get("scope")))throw KftcFailure.invalidRequest();
            return builder.uri(URI.create(ORIGIN+op.path())).header("Content-Type","application/x-www-form-urlencoded; charset=UTF-8").POST(HttpRequest.BodyPublishers.ofString(encoded(fields))).build();
        }
        if(request.token()==null)throw KftcFailure.invalidRequest();
        KftcValues.pattern(request.token().reveal(),"[A-Za-z0-9._~+/-]+=*");builder.header("Authorization","Bearer "+request.token().reveal());
        if(transfer){
            if(request.encoding()!=KftcRequest.Encoding.JSON||!"POST".equals(op.method()))throw KftcFailure.invalidRequest();
            try{return builder.uri(URI.create(ORIGIN+op.path())).header("Content-Type","application/json; charset=UTF-8").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(fields))).build();}catch(com.fasterxml.jackson.core.JacksonException ignored){throw KftcFailure.invalidRequest();}
        }
        if(op==KftcOperation.ACCOUNT_UNLINK){
            if(request.encoding()!=KftcRequest.Encoding.JSON||!fields.keySet().equals(java.util.Set.of("bank_tran_id","scope","fintech_use_num"))||!java.util.Set.of("inquiry","transfer").contains(fields.get("scope")))throw KftcFailure.invalidRequest();
            KftcValues.fintech(String.valueOf(fields.get("fintech_use_num")));KftcValues.pattern(String.valueOf(fields.get("bank_tran_id")),"[A-Za-z0-9]{20}");
            try{return builder.uri(URI.create(ORIGIN+op.path())).header("Content-Type","application/json; charset=UTF-8").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(fields))).build();}catch(com.fasterxml.jackson.core.JacksonException ignored){throw KftcFailure.invalidRequest();}
        }
        if(request.encoding()!=KftcRequest.Encoding.QUERY||!"GET".equals(op.method()))throw KftcFailure.invalidRequest();
        java.util.Set<String> allowed;
        if(op==KftcOperation.ACCOUNT_LIST||op==KftcOperation.REGISTERED_ACCOUNTS){allowed=op==KftcOperation.ACCOUNT_LIST?java.util.Set.of("user_seq_no"):java.util.Set.of("user_seq_no","include_cancel_yn","sort_order");if(!fields.keySet().equals(allowed))throw KftcFailure.invalidRequest();KftcValues.pattern(String.valueOf(fields.get("user_seq_no")),"[A-Za-z0-9]{10}");if(op==KftcOperation.REGISTERED_ACCOUNTS&&(!java.util.Set.of("Y","N").contains(fields.get("include_cancel_yn"))||!java.util.Set.of("A","D").contains(fields.get("sort_order"))))throw KftcFailure.invalidRequest();}
        else if(op==KftcOperation.BALANCE)allowed=java.util.Set.of("fintech_use_num","bank_tran_id","tran_dtime");
        else if(op==KftcOperation.TRANSACTIONS)allowed=java.util.Set.of("fintech_use_num","bank_tran_id","tran_dtime","inquiry_type","inquiry_base","from_date","from_time","to_date","to_time","sort_order","befor_inquiry_trace_info");
        else throw KftcFailure.invalidRequest();
        if(!allowed.containsAll(fields.keySet()))throw KftcFailure.invalidRequest();
        return builder.uri(URI.create(ORIGIN+op.path()+"?"+encoded(fields))).GET().build();
    }
    private static String encoded(java.util.Map<String,Object> fields){return fields.entrySet().stream().map(e->encode(e.getKey())+"="+encode(String.valueOf(e.getValue()))).collect(Collectors.joining("&"));}
    private static String encode(String value) { return URLEncoder.encode(value,StandardCharsets.UTF_8); }
    static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result=new CompletableFuture<>();
        private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        private Flow.Subscription subscription;
        public CompletionStage<byte[]> getBody() { return result; }
        public void onSubscribe(Flow.Subscription value) { subscription=value;value.request(1); }
        public void onNext(List<ByteBuffer> buffers) {
            if(result.isDone())return;
            for(ByteBuffer buffer:buffers) {
                if(buffer.remaining()>MAX_BODY-bytes.size()){subscription.cancel();result.completeExceptionally(KftcFailure.invalidResponse());return;}
                byte[] part=new byte[buffer.remaining()];buffer.get(part);bytes.writeBytes(part);
            }
            subscription.request(1);
        }
        public void onError(Throwable ignored) { result.completeExceptionally(new KftcFailure(KftcFailure.Reason.NETWORK)); }
        public void onComplete() { result.complete(bytes.toByteArray()); }
    }
}
