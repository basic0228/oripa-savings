package local.oripa;

import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.*;
import org.springframework.security.web.context.*;
import org.springframework.security.web.csrf.*;
import org.springframework.web.cors.*;
import org.springframework.util.StringUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
class SecurityConfig {
  record Member(UUID id,String email,String nickname,long credentialVersion) implements java.io.Serializable { Member(UUID id,String email,String nickname){this(id,email,nickname,0);} }
  static Member memberOrNull(){Authentication a=SecurityContextHolder.getContext().getAuthentication();return a!=null&&a.isAuthenticated()&&a.getPrincipal() instanceof Member m?m:null;}
  static UUID currentUser(){Member m=memberOrNull();if(m==null)throw Api.fault(401,"AUTH_REQUIRED","로그인이 필요하거나 세션이 만료되었습니다.","SIGN_IN");return m.id();}
  @Bean PasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder(12);}
  // Disable Boot's generated development password. Only the JSON local login is exposed.
  @Bean UserDetailsService noGeneratedUser(){return name->{throw new UsernameNotFoundException("Local session login required");};}
  @Bean SecurityContextRepository contexts(){return new HttpSessionSecurityContextRepository();}
  @Bean CookieCsrfTokenRepository csrfRepository(RuntimePolicy policy){
    CookieCsrfTokenRepository r=CookieCsrfTokenRepository.withHttpOnlyFalse();r.setCookieName("ORIPA_XSRF");r.setHeaderName("X-ORIPA-CSRF");
    r.setCookieCustomizer(c->c.path("/").sameSite("Strict").secure(policy.secureCookies));return r;
  }
  @Bean SecurityFilterChain security(HttpSecurity http,CookieCsrfTokenRepository csrf,SecurityContextRepository contexts,ObjectMapper json,RuntimePolicy policy,AuthService authService,SessionSecurityPolicy sessions)throws Exception {
    AuthenticationEntryPoint unauthorized=(req,res,e)->write(json,res,Api.fault(401,"AUTH_REQUIRED","로그인이 필요하거나 세션이 만료되었습니다.","SIGN_IN"));
    http.cors(c->c.configurationSource(req->{CorsConfiguration cc=new CorsConfiguration();cc.setAllowedOrigins(policy.publicMode?List.of(policy.origin):List.of(policy.origin,"http://127.0.0.1:8087"));cc.setAllowedMethods(List.of("GET","POST","OPTIONS"));cc.setAllowedHeaders(List.of("Content-Type","X-ORIPA-CSRF"));cc.setAllowCredentials(true);cc.setMaxAge(600L);return cc;}))
      .csrf(c->c.csrfTokenRepository(csrf).csrfTokenRequestHandler(new SpaCsrfHandler()))
      .securityContext(c->c.securityContextRepository(contexts).requireExplicitSave(true))
      .addFilterAfter(new SessionVersionFilter(authService,json,sessions),org.springframework.security.web.context.SecurityContextHolderFilter.class)
      .requestCache(AbstractHttpConfigurer::disable)
      .formLogin(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable)
      .authorizeHttpRequests(a->{if(policy.publicMode)a.requestMatchers(HttpMethod.GET,"/","/index.html","/assets/**","/favicon.ico").permitAll();a.requestMatchers(HttpMethod.OPTIONS,"/**").permitAll()
        .requestMatchers(HttpMethod.GET,"/api/v1/mock/health","/api/v1/auth/session","/api/v1/packs","/api/v1/packs/*","/api/v1/catalog/**","/api/v1/bank-links/callback").permitAll()
        .requestMatchers(HttpMethod.POST,"/api/v1/auth/register","/api/v1/auth/login","/api/v1/auth/password-reset/request","/api/v1/auth/password-reset/confirm","/api/v1/auth/email-verification/confirm").permitAll()
        .anyRequest().authenticated();})
      .exceptionHandling(e->e.authenticationEntryPoint(unauthorized).accessDeniedHandler((req,res,ex)->write(json,res,Api.fault(403,ex instanceof CsrfException?"CSRF_INVALID":"ACCESS_DENIED",ex instanceof CsrfException?"보안 세션을 새로 확인한 뒤 다시 시도해 주세요.":"접근할 수 없습니다.",ex instanceof CsrfException?"REFRESH_SESSION":"NONE"))))
      .logout(l->l.logoutUrl("/api/v1/auth/logout").invalidateHttpSession(true).clearAuthentication(true).addLogoutHandler((req,res,auth)->res.addHeader("Set-Cookie",org.springframework.http.ResponseCookie.from("ORIPA_SESSION","").path("/api").httpOnly(true).sameSite("Strict").secure(policy.secureCookies).maxAge(0).build().toString()))
        .logoutSuccessHandler((req,res,auth)->{res.setContentType("application/json;charset=UTF-8");json.writeValue(res.getOutputStream(),Api.ok(Api.obj("signedOut",true)));}));
    return http.build();
  }
  static void write(ObjectMapper json,HttpServletResponse res,Api.Fault fault)throws IOException{res.setStatus(fault.status);res.setContentType("application/json;charset=UTF-8");json.writeValue(res.getOutputStream(),Api.error(fault));}
  /** Official 6.5 SPA pattern: token only in cookie/header, never in JSON or logs. */
  static final class SpaCsrfHandler implements CsrfTokenRequestHandler {
    final CsrfTokenRequestHandler plain=new CsrfTokenRequestAttributeHandler(),xor=new XorCsrfTokenRequestAttributeHandler();
    public void handle(HttpServletRequest req,HttpServletResponse res,Supplier<CsrfToken> token){xor.handle(req,res,token);token.get();}
    public String resolveCsrfTokenValue(HttpServletRequest req,CsrfToken token){return (StringUtils.hasText(req.getHeader(token.getHeaderName()))?plain:xor).resolveCsrfTokenValue(req,token);}
  }
}
