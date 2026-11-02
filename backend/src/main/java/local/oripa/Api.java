package local.oripa;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataAccessException;

final class Api {
  static UUID user(){return SecurityConfig.currentUser();}
  static Map<String,Object> obj(Object... pairs) {
    Map<String,Object> m=new LinkedHashMap<>();
    for(int i=0;i<pairs.length;i+=2) if(pairs[i+1]!=null)m.put((String)pairs[i],pairs[i+1]);
    return m;
  }
  static Map<String,Object> meta(){SecurityConfig.Member m=SecurityConfig.memberOrNull();return obj("mode","MOCK","realMoneyMoved",false,"requestId",org.slf4j.MDC.get("oripaRequestId")==null?UUID.randomUUID().toString():org.slf4j.MDC.get("oripaRequestId"),"memberId",m==null?null:m.id());}
  static Map<String,Object> ok(Object data){Map<String,Object> m=obj("meta",meta());m.put("data",data);return m;}
  static Map<String,Object> error(Fault f){if(org.slf4j.MDC.get("oripaRequestId")!=null)org.slf4j.MDC.put("oripaErrorCode",f.code);return obj("error",obj("code",f.code,"message",f.getMessage(),"retryable",f.retryable,"nextAction",f.next,"openingId",f.openingId),"meta",meta());}
  static Fault fault(int status,String code,String msg,String next){return new Fault(status,code,msg,next,null);}
  static String str(Map<String,Object> row,String key){return Objects.toString(row.get(key),null);}
  static UUID id(Map<String,Object> row,String key){return (UUID)row.get(key);}
  static class Fault extends RuntimeException {
    final int status; final String code,next,openingId; final boolean retryable;
    Fault(int status,String code,String msg,String next,String openingId){super(msg);this.status=status;this.code=code;this.next=next;this.openingId=openingId;this.retryable=status==503;}
  }
}

@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE+20)
@Component
class LocalBoundary extends org.springframework.web.filter.OncePerRequestFilter {
  private final ObjectMapper json; private final RuntimePolicy policy;
  LocalBoundary(ObjectMapper json,RuntimePolicy policy){this.json=json;this.policy=policy;}
  @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException {
    res.setHeader("Cache-Control","no-store");res.setHeader("X-Content-Type-Options","nosniff");
    String host=req.getHeader("Host"),from=req.getHeader("Origin");
    boolean local=Set.of("127.0.0.1","::1","0:0:0:0:0:0:0:1").contains(req.getRemoteAddr());
    boolean hostOk=host!=null&&host.matches("(127\\.0\\.0\\.1|localhost)(:[0-9]+)?");
    boolean originOk=from==null||from.equals(policy.origin)||from.equals("http://127.0.0.1:"+req.getLocalPort());
    if(policy.publicMode){
      res.setHeader("Content-Security-Policy","default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:"+(policy.catalogPublished?" https://cards.image.pokemonkorea.co.kr https://data1.pokemonkorea.co.kr https://pokemonkorea.co.kr https://www.pokemonkorea.co.kr":"")+"; connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'");
      res.setHeader("Referrer-Policy","same-origin");res.setHeader("Permissions-Policy","camera=(), microphone=(), geolocation=()");
      if(req.isSecure())res.setHeader("Strict-Transport-Security","max-age=31536000");
      boolean health="GET".equals(req.getMethod())&&"/api/v1/mock/health".equals(req.getRequestURI())&&"healthcheck.railway.app".equals(host)&&from==null;
      boolean sameHost=host!=null&&(host.equalsIgnoreCase(policy.publicHost)||host.equalsIgnoreCase(policy.publicHost+":443"));
      boolean sameOrigin=from==null||from.equals(policy.origin);
      if(health||(sameHost&&sameOrigin&&req.isSecure())){chain.doFilter(req,res);return;}
      write(res,Api.fault(403,"ORIGIN_REQUIRED","접속 주소를 확인해 주세요.","NONE"));return;
    }
    if(!local||!hostOk||!originOk){write(res,Api.fault(403,"LOCAL_ONLY","로컬 데모에서만 이용할 수 있습니다.","NONE"));return;}
    chain.doFilter(req,res);
  }
  private void write(HttpServletResponse res,Api.Fault f)throws IOException{res.setStatus(f.status);res.setContentType("application/json;charset=UTF-8");json.writeValue(res.getOutputStream(),Api.error(f));}
}

@RestControllerAdvice
class Errors {
  @ExceptionHandler(Api.Fault.class) ResponseEntity<?> fault(Api.Fault e){return ResponseEntity.status(e.status).body(Api.error(e));}
  @ExceptionHandler({HttpMessageNotReadableException.class,MethodArgumentNotValidException.class,MethodArgumentTypeMismatchException.class,IllegalArgumentException.class})
  ResponseEntity<?> invalid(Exception e){return fault(Api.fault(400,"VALIDATION_ERROR","요청 형식과 허용된 항목을 확인해 주세요.","CORRECT_INPUT"));}
  @ExceptionHandler(DataAccessException.class) ResponseEntity<?> database(DataAccessException e){
    return fault(Api.fault(503,"MOCK_TEMPORARILY_UNAVAILABLE","모의 저장소 응답을 확인하지 못했습니다. 같은 요청으로 상태를 확인해 주세요.","RETRY_SAME_REQUEST"));
  }
  @ExceptionHandler(Exception.class) ResponseEntity<?> unexpected(Exception e){
    return fault(Api.fault(500,"INTERNAL_ERROR","처리 결과를 확인하지 못했습니다. 기존 거래를 조회해 주세요.","POLL_STATUS"));
  }
}
