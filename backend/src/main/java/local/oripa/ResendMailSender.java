package local.oripa;

import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component class ResendMailSender {
  record Reply(int status,String body,String retryAfter){}
  record Result(boolean sent,boolean retryable,UUID messageId,String code,long retryAfterSeconds){
    static Result retry(String code,long delay){return new Result(false,true,null,code,delay);}
    static Result failed(String code){return new Result(false,false,null,code,0);}
  }
  interface Transport{Reply send(HttpRequest request)throws Exception;}
  final MemberMailDelivery delivery;final ObjectMapper json;final Clock clock;final Transport transport;
  @Autowired ResendMailSender(MemberMailDelivery delivery,ObjectMapper json,Clock clock){
    this(delivery,json,clock,liveTransport());
  }
  ResendMailSender(MemberMailDelivery delivery,ObjectMapper json,Clock clock,Transport transport){this.delivery=delivery;this.json=json;this.clock=clock;this.transport=transport;}
  private static Transport liveTransport(){
    HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    return request->{var response=client.send(request,HttpResponse.BodyHandlers.ofString());return new Reply(response.statusCode(),response.body(),response.headers().firstValue("Retry-After").orElse(""));};
  }
  Result send(MailOutbox.Lease job){
    if(!delivery.asynchronous)return Result.failed("DELIVERY_DISABLED");
    if(!job.expires().isAfter(clock.instant())||!job.firstAttempt().plus(Duration.ofHours(23)).isAfter(clock.instant()))return Result.failed("RETRY_WINDOW_CLOSED");
    try{
      var message=job.payload();boolean verify=message.purpose().equals("VERIFY_EMAIL");
      String text="ORIPA\n\n"+(verify?"이메일 주소를 확인하려면 아래 링크에서 인증을 완료해 주세요. 링크는 요청 후 24시간 동안 사용할 수 있어요.":"비밀번호를 바꾸려면 아래 링크에서 새 비밀번호를 입력해 주세요. 링크는 요청 후 30분 동안 사용할 수 있어요.")+"\n\n"+message.link()+"\n\n본인이 요청하지 않았다면 이 메일을 무시해 주세요.";
      Map<String,Object> payload=new LinkedHashMap<>();
      payload.put("from","ORIPA <"+message.from()+">");payload.put("to",List.of(message.to()));
      payload.put("subject",verify?"ORIPA 이메일 인증 안내":"ORIPA 비밀번호 재설정 안내");payload.put("text",text);
      byte[] body=json.writeValueAsBytes(payload);
      HttpRequest request=HttpRequest.newBuilder(URI.create("https://api.resend.com/emails")).timeout(Duration.ofSeconds(15)).header("Authorization","Bearer "+delivery.apiKey).header("Content-Type","application/json").header("Idempotency-Key","oripa-member-mail/"+job.id()).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
      Reply response=transport.send(request);
      if(response.status()>=200&&response.status()<300){
        if(response.body().length()>65536)return Result.retry("PROVIDER_RESPONSE_INVALID",30);
        try{return new Result(true,false,UUID.fromString(json.readTree(response.body()).path("id").asText()),null,0);}
        catch(Exception ignored){return Result.retry("PROVIDER_RESPONSE_INVALID",30);}
      }
      if(response.status()==429)return Result.retry("PROVIDER_RATE_LIMIT",retryAfter(response.retryAfter(),clock.instant()));
      if(response.status()>=500)return Result.retry("PROVIDER_TEMPORARY_FAILURE",30);
      if(response.status()==409&&response.body().length()<65536){
        try{if(json.readTree(response.body()).path("name").asText().equals("concurrent_idempotent_requests"))return Result.retry("PROVIDER_CONCURRENT_REQUEST",5);}catch(Exception ignored){}
      }
      return Result.failed(response.status()==401||response.status()==403?"PROVIDER_CONFIGURATION_REJECTED":"PROVIDER_REQUEST_REJECTED");
    }catch(InterruptedException ignored){Thread.currentThread().interrupt();return Result.retry("PROVIDER_CONNECTION_UNCERTAIN",30);}
    catch(Exception ignored){return Result.retry("PROVIDER_CONNECTION_UNCERTAIN",30);}
  }
  static long retryAfter(String header,Instant now){
    try{return Math.min(86400,Math.max(1,Long.parseLong(header.trim())));}
    catch(Exception ignored){try{return Math.min(86400,Math.max(1,Duration.between(now,ZonedDateTime.parse(header,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).getSeconds()));}catch(Exception e){return 60;}}
  }
}
