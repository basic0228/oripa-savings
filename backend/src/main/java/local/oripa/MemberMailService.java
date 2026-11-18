package local.oripa;
import java.util.*;import java.time.*;import java.security.*;import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;import org.springframework.context.annotation.*;import org.springframework.core.env.Environment;
import static local.oripa.Api.*;

@Configuration class MemberMailClockConfiguration { @Bean Clock memberMailClock(){return Clock.systemUTC();} }

@Service class MemberMailService {
 final Db db;final AuthService auth;final MemberMailDelivery delivery;final Clock clock;final String origin;final SecureRandom random=new SecureRandom();final Limits limits;
 MemberMailService(Db db,AuthService auth,MemberMailDelivery delivery,Clock clock,RuntimePolicy policy){this.db=db;this.auth=auth;this.delivery=delivery;this.clock=clock;origin=policy.origin;limits=new Limits(clock);}
 Map<String,Object> capabilities(){return obj("emailVerification",delivery.enabled,"passwordReset",delivery.enabled,"delivery",delivery.mode);}
 void available(){if(!delivery.enabled)throw fault(503,"MAIL_UNAVAILABLE","이메일 기능을 준비하고 있어요. 기존 로그인과 체험은 계속 이용할 수 있어요.","TRY_LATER");}
 Map<String,Object> accepted(){return obj("accepted",true,"message","해당 계정이 있으면 안내 메일을 받을 수 있어요. 메일이 보이지 않으면 잠시 후 다시 요청해 주세요.");}
 Map<String,Object> requestReset(String email,String ip){available();String canonical=auth.email(email);limits.use("reset-ip:"+ip,30);limits.use("reset-email:"+HexFormat.of().formatHex(hash(canonical)),3);if(delivery.resend!=null){delivery.resend.enqueue(()->sendReset(canonical),false);return accepted();}long start=System.nanoTime();try{Map<String,Object> row=db.one("memberByEmail",obj("email",canonical));if(row!=null&&"ACTIVE".equals(row.get("status")))try{issue((UUID)row.get("user_id"),"RESET_PASSWORD");}catch(Fault e){if(!e.code.equals("MAIL_UNAVAILABLE"))throw e;org.slf4j.LoggerFactory.getLogger(MemberMailService.class).warn("mail_delivery_unavailable requestId={} purpose=RESET_PASSWORD",org.slf4j.MDC.get("oripaRequestId"));}return accepted();}finally{long remaining=300_000_000L-(System.nanoTime()-start);while(remaining>0&&!Thread.currentThread().isInterrupted()){java.util.concurrent.locks.LockSupport.parkNanos(remaining);remaining=300_000_000L-(System.nanoTime()-start);}}}
 Map<String,Object> requestVerification(String ip){available();UUID user=SecurityConfig.currentUser();limits.use("verify-ip:"+ip,30);limits.use("verify-user:"+user,3);if(delivery.resend!=null)delivery.resend.enqueue(()->issueViaResend(user,"VERIFY_EMAIL"),true);else issue(user,"VERIFY_EMAIL");return obj("accepted",true,"message","이메일 인증 안내를 요청했어요. 메일함을 확인해 주세요.");}
 private void issue(UUID user, String purpose) {
   db.tx(() -> {
     QueuedMail mail = prepare(user, purpose, origin, true);
     if (mail != null) delivery.sendStub(mail.message());
     return null;
   });
 }
 boolean scheduleSignupVerification(UUID user) {
   return delivery.resend != null && delivery.resend.enqueue(() -> issueViaResend(user, "VERIFY_EMAIL"), false);
 }

 private void sendReset(String canonicalEmail) {
   Map<String,Object> member = db.one("memberByEmail", obj("email", canonicalEmail));
   if (member != null && "ACTIVE".equals(member.get("status"))) {
     issueViaResend((UUID) member.get("user_id"), "RESET_PASSWORD");
   }
 }

 private record QueuedMail(UUID id, Instant issuedAt, MemberMailDelivery.Message message) {}

 private QueuedMail prepare(UUID user, String purpose, String linkOrigin, boolean supersedeImmediately) {
   Map<String,Object> member = db.one("mailMemberLock", obj("user", user));
   if (member == null || !"ACTIVE".equals(member.get("status")) || member.get("email_normalized") == null) return null;
   boolean verification = purpose.equals("VERIFY_EMAIL");
   if (verification && Boolean.TRUE.equals(member.get("email_verified"))) return null;

   String email = str(member, "email_normalized");
   Instant now = clock.instant();
   byte[] bytes = new byte[32];
   random.nextBytes(bytes);
   String bearer = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
   UUID tokenId = UUID.randomUUID();
   Instant expires = now.plus(verification ? Duration.ofHours(24) : Duration.ofMinutes(30));
   if (supersedeImmediately) db.write("mailSupersede", obj("user", user, "purpose", purpose, "now", now));
   db.write("mailTokenInsert", obj("id", tokenId, "user", user, "purpose", purpose, "hash", hash(bearer),
       "emailHash", hash(email), "version", member.get("credential_version"), "now", now, "expires", expires));
   String route = verification ? "verify-email" : "reset-password";
   return new QueuedMail(tokenId, now, new MemberMailDelivery.Message(purpose, email,
       linkOrigin + "/#/" + route + "?token=" + bearer));
 }

 private void issueViaResend(UUID user, String purpose) {
   QueuedMail mail = db.tx(() -> prepare(user, purpose, delivery.resend.origin, false));
   if (mail == null) return;

   ResendMemberMail.Result result = delivery.resend.send(mail.id(), mail.message());
   if (result == ResendMemberMail.Result.UNKNOWN) return;
   db.tx(() -> {
     db.one("mailMemberLock", obj("user", user));
     if (result == ResendMemberMail.Result.SENT) {
       db.write("mailSupersedeOlder", obj("id", mail.id(), "user", user, "purpose", purpose,
           "issuedAt", mail.issuedAt(), "now", clock.instant()));
     } else {
       db.write("mailRevokeDelivery", obj("id", mail.id(), "now", clock.instant()));
     }
     return null;
   });
 }

 void confirmLimit(String ip){limits.use("confirm-ip:"+ip,30);}
 Map<String,Object> verify(String bearer){available();return consume(bearer,"VERIFY_EMAIL",null);}
 Map<String,Object> reset(String bearer,String password){available();auth.password(password);if(bearer==null||!bearer.matches("[A-Za-z0-9_-]{43}")||db.one("mailTokenLookup",obj("hash",hash(bearer)))==null)throw invalid();String encoded=auth.passwords.encode(password);return consume(bearer,"RESET_PASSWORD",encoded);}
 Map<String,Object> consume(String bearer,String purpose,String encoded){if(bearer==null||!bearer.matches("[A-Za-z0-9_-]{43}"))throw invalid();byte[] digest=hash(bearer);Map<String,Object> found=db.one("mailTokenLookup",obj("hash",digest));if(found==null)throw invalid();UUID user=(UUID)found.get("user_id");return db.tx(()->{Map<String,Object> member=db.one("mailMemberLock",obj("user",user)),token=db.one("mailTokenLock",obj("hash",digest));Instant now=clock.instant();if(member==null||token==null||!"ACTIVE".equals(member.get("status"))||!purpose.equals(token.get("purpose"))||token.get("consumed_at")!=null||token.get("superseded_at")!=null||!instant(token.get("expires_at")).isAfter(now)||((Number)token.get("credential_version")).longValue()!=((Number)member.get("credential_version")).longValue()||!MessageDigest.isEqual((byte[])token.get("email_hash"),hash(str(member,"email_normalized"))))throw invalid();db.write("mailTokenConsume",obj("id",token.get("token_id"),"now",now));if(purpose.equals("VERIFY_EMAIL")){db.write("mailMarkVerified",obj("user",user,"now",now));db.write("mailSupersede",obj("user",user,"purpose",purpose,"now",now));}else{db.write("mailSetPassword",obj("user",user,"hash",encoded,"now",now));db.write("mailSupersedeAll",obj("user",user,"now",now));}return obj("completed",true,"action",purpose);});}
 static Fault invalid(){return fault(400,"INVALID_OR_EXPIRED_TOKEN","링크가 만료됐거나 이미 사용됐어요. 새 안내를 요청해 주세요.","REQUEST_NEW_LINK");}
 static byte[] hash(String value){try{return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));}catch(Exception e){throw new IllegalStateException("Hash unavailable");}}
 static Instant instant(Object value){if(value instanceof Instant i)return i;if(value instanceof java.sql.Timestamp t)return t.toInstant();return ((java.time.OffsetDateTime)value).toInstant();}
 static final class Limits {record Entry(int count,Instant until){}final Clock clock;final Map<String,Entry> entries=new LinkedHashMap<>();Limits(Clock c){clock=c;}synchronized void use(String key,int max){Instant now=clock.instant();entries.entrySet().removeIf(e->!e.getValue().until().isAfter(now));while(entries.size()>1000)entries.remove(entries.keySet().iterator().next());Entry e=entries.get(key);if(e!=null&&e.count()>=max)throw fault(429,"TOO_MANY_ATTEMPTS","요청이 많아요. 15분 후 다시 시도해 주세요.","WAIT_AND_RETRY");entries.put(key,new Entry(e==null?1:e.count()+1,e==null?now.plusSeconds(900):e.until()));}}
}
