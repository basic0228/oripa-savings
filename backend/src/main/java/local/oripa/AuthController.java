package local.oripa;

import java.util.*;
import java.time.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.http.*;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.csrf.*;
import static local.oripa.Api.*;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {
  record Signup(@NotBlank @Size(max=254)String email,@NotNull @Size(max=72)String password,@NotBlank @Size(max=24)String nickname,JsonNode collectorParticipation){}
  record Login(@NotBlank @Size(max=254)String email,@NotNull @Size(max=72)String password){}
  final AuthService auth;final SecurityContextRepository contexts;final CookieCsrfTokenRepository csrf;final SessionSecurityPolicy sessions;
  final Attempts attempts=new Attempts();final MemberMailService mail;
  AuthController(AuthService auth,SecurityContextRepository contexts,CookieCsrfTokenRepository csrf,MemberMailService mail,SessionSecurityPolicy sessions){this.mail=mail;this.auth=auth;this.contexts=contexts;this.csrf=csrf;this.sessions=sessions;}
  @GetMapping("/session") Map<String,Object> session(HttpServletRequest req){
    boolean expired=req.getRequestedSessionId()!=null&&!req.isRequestedSessionIdValid();
    req.getSession(true); // Anonymous session also participates in fixation protection.
    SecurityConfig.Member member=SecurityConfig.memberOrNull();
    return ok(obj("authenticated",member!=null,"member",member==null?null:auth.me(),"csrfReady",true,"sessionExpired",expired,"mailCapabilities",mail.capabilities()));
  }
  @PostMapping("/register") ResponseEntity<?> register(@Valid @RequestBody Signup input,HttpServletRequest req){
    attempts.use("register:"+req.getRemoteAddr(),20);
    JsonNode choice=input.collectorParticipation();
    if(choice!=null&&!choice.isNull()&&!choice.isBoolean())throw fault(400,"VALIDATION_ERROR","순위 공개 선택을 다시 확인해 주세요.","CORRECT_INPUT");
    Map<String,Object> member=new LinkedHashMap<>(auth.register(input.email(),input.password(),input.nickname(),choice!=null&&choice.isBoolean()&&choice.booleanValue()));
    boolean requested=mail.scheduleSignupVerification(UUID.fromString(member.get("id").toString()));
    member.put("verificationRequested",requested);
    return ResponseEntity.status(201).body(ok(member));
  }
  @PostMapping("/login") Map<String,Object> login(@Valid @RequestBody Login input,HttpServletRequest req,HttpServletResponse res){
    String key="login:"+req.getRemoteAddr()+":"+digest(input.email().trim().toLowerCase(Locale.ROOT));
    String ip="login-ip:"+req.getRemoteAddr();attempts.reserve(key,5,ip,40);
    SecurityConfig.Member member;
    member=auth.authenticate(input.email(),input.password());
    attempts.clear(key);
    var token=UsernamePasswordAuthenticationToken.authenticated(member,null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER")));
    new ChangeSessionIdAuthenticationStrategy().onAuthentication(token,req,res);
    new CsrfAuthenticationStrategy(csrf).onAuthentication(token,req,res);
    var context=SecurityContextHolder.createEmptyContext();context.setAuthentication(token);SecurityContextHolder.setContext(context);
    sessions.authenticated(req.getSession(true));contexts.saveContext(context,req,res);
    return ok(obj("member",auth.me()));
  }
  static String digest(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
  /** Atomic admission before BCrypt. Bounded, process-local abuse guard, not distributed protection. */
  static final class Attempts {
    record Window(int count,Instant until){}
    final Map<String,Window> entries=new LinkedHashMap<>();
    final Clock clock;
    Attempts(){this(Clock.systemUTC());}
    Attempts(Clock clock){this.clock=clock;}
    synchronized void use(String key,int limit){
      Instant now=clock.instant();prune(now);check(key,limit);
      capacity(entries.containsKey(key)?0:1);increment(key,now);
    }
    synchronized void reserve(String key,int limit,String aggregate,int aggregateLimit){
      if(key.equals(aggregate))throw new IllegalArgumentException("Distinct attempt keys required");
      Instant now=clock.instant();prune(now);check(key,limit);check(aggregate,aggregateLimit);
      capacity((entries.containsKey(key)?0:1)+(entries.containsKey(aggregate)?0:1));
      increment(key,now);increment(aggregate,now);
    }
    synchronized void clear(String key){entries.remove(key);}
    private void check(String key,int limit){Window w=entries.get(key);if(w!=null&&w.count()>=limit)throw limited();}
    private void capacity(int additional){if(entries.size()+additional>1000)throw limited();}
    private void increment(String key,Instant now){Window w=entries.get(key);entries.put(key,new Window(w==null?1:w.count()+1,w==null?now.plusSeconds(900):w.until()));}
    private void prune(Instant now){entries.entrySet().removeIf(e->!e.getValue().until().isAfter(now));}
    private Fault limited(){return fault(429,"TOO_MANY_ATTEMPTS","시도 횟수가 많습니다. 15분 후 다시 시도해 주세요.","WAIT_AND_RETRY");}
  }
}