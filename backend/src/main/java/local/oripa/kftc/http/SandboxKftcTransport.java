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
        request.operation().requireExecutableContract();
        if(!settings.sandboxQueriesEnabled())throw new KftcFailure(KftcFailure.Reason.DISABLED);
        if(request.encoding()!=KftcRequest.Encoding.QUERY||request.token()==null||!"GET".equals(request.operation().method()))throw KftcFailure.invalidRequest();
        java.util.Set<String> allowed=request.operation()==KftcOperation.BALANCE
            ?java.util.Set.of("fintech_use_num","bank_tran_id","tran_dtime")
            :java.util.Set.of("fintech_use_num","bank_tran_id","tran_dtime","inquiry_type","inquiry_base","from_date","from_time","to_date","to_time","sort_order","befor_inquiry_trace_info");
        if(!allowed.containsAll(request.fields().keySet()))throw KftcFailure.invalidRequest();
        KftcValues.pattern(request.token().reveal(),"[A-Za-z0-9._~+/-]+=*");
        String query=request.fields().entrySet().stream().map(e->encode(e.getKey())+"="+encode(String.valueOf(e.getValue()))).collect(Collectors.joining("&"));
        HttpRequest wire=HttpRequest.newBuilder(URI.create(ORIGIN+request.operation().path()+"?"+query))
            .timeout(Duration.ofSeconds(10)).header("Accept","application/json").header("Authorization","Bearer "+request.token().reveal()).GET().build();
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
