package local.oripa;

import java.util.*;
import java.time.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.http.*;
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
  record Signup(@NotBlank @Size(max=254)String email,@NotNull @Size(max=72)String password,@NotBlank @Size(max=24)String nickname){}
  record Login(@NotBlank @Size(max=254)String email,@NotNull @Size(max=72)String password){}
  final AuthService auth;final SecurityContextRepository contexts;final CookieCsrfTokenRepository csrf;final int idleSeconds;
  final Attempts attempts=new Attempts();final MemberMailService mail;
  AuthController(AuthService auth,SecurityContextRepository contexts,CookieCsrfTokenRepository csrf,MemberMailService mail,@Value("${oripa.session-idle-seconds:1800}")int idleSeconds){this.mail=mail;this.auth=auth;this.contexts=contexts;this.csrf=csrf;if(idleSeconds<2||idleSeconds>86400)throw new IllegalArgumentException("Session interval out of range");this.idleSeconds=idleSeconds;}
  @GetMapping("/session") Map<String,Object> session(HttpServletRequest req){
    boolean expired=req.getRequestedSessionId()!=null&&!req.isRequestedSessionIdValid();
    req.getSession(true); // Anonymous session also participates in fixation protection.
    SecurityConfig.Member member=SecurityConfig.memberOrNull();
    return ok(obj("authenticated",member!=null,"member",member==null?null:auth.me(),"csrfReady",true,"sessionExpired",expired,"mailCapabilities",mail.capabilities()));
  }
  @PostMapping("/register") ResponseEntity<?> register(@Valid @RequestBody Signup input,HttpServletRequest req){
    attempts.check("register:"+req.getRemoteAddr(),20);attempts.failure("register:"+req.getRemoteAddr());
    return ResponseEntity.status(201).body(ok(auth.register(input.email(),input.password(),input.nickname())));
  }
  @PostMapping("/login") Map<String,Object> login(@Valid @RequestBody Login input,HttpServletRequest req,HttpServletResponse res){
    String key="login:"+req.getRemoteAddr()+":"+digest(input.email().trim().toLowerCase(Locale.ROOT));
    String ip="login-ip:"+req.getRemoteAddr();attempts.check(key,5);attempts.check(ip,40);
    SecurityConfig.Member member;
    try{member=auth.authenticate(input.email(),input.password());}catch(Fault e){attempts.failure(key);attempts.failure(ip);throw e;}
    attempts.clear(key);
    var token=UsernamePasswordAuthenticationToken.authenticated(member,null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER")));
    new ChangeSessionIdAuthenticationStrategy().onAuthentication(token,req,res);
    new CsrfAuthenticationStrategy(csrf).onAuthentication(token,req,res);
    var context=SecurityContextHolder.createEmptyContext();context.setAuthentication(token);SecurityContextHolder.setContext(context);
    req.getSession(true).setMaxInactiveInterval(idleSeconds);contexts.saveContext(context,req,res);
    return ok(obj("member",auth.me()));
  }
  static String digest(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
  static final class Attempts {
    record Window(int count,Instant until){}
    final Map<String,Window> entries=new LinkedHashMap<>();
    synchronized void check(String key,int limit){prune();Window w=entries.get(key);if(w!=null&&w.count()>=limit)throw fault(429,"TOO_MANY_ATTEMPTS","시도 횟수가 많습니다. 15분 후 다시 시도해 주세요.","WAIT_AND_RETRY");}
    synchronized void failure(String key){prune();Window w=entries.get(key);entries.put(key,new Window(w==null?1:w.count()+1,w==null?Instant.now().plusSeconds(900):w.until()));}
    synchronized void clear(String key){entries.remove(key);}
    void prune(){Instant now=Instant.now();entries.entrySet().removeIf(e->!e.getValue().until().isAfter(now));while(entries.size()>1000)entries.remove(entries.keySet().iterator().next());}
  }
}
