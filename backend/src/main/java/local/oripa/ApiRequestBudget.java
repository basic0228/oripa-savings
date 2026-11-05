package local.oripa;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/** Bound JSON parsing memory before validation. No uploads are part of the API contract. */
@Component @Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE+30)
final class ApiRequestBudget extends OncePerRequestFilter {
    static final int MAX_BYTES=32*1024;
    private final ObjectMapper json;
    ApiRequestBudget(ObjectMapper json){this.json=json;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
        if(!request.getRequestURI().startsWith("/api/v1/")||!"POST".equals(request.getMethod())){chain.doFilter(request,response);return;}
        if(request.getContentLengthLong()>MAX_BYTES){reject(response);return;}
        byte[] body=request.getInputStream().readNBytes(MAX_BYTES+1);
        try{
            if(body.length>MAX_BYTES){reject(response);return;}
            chain.doFilter(new HttpServletRequestWrapper(request){
                @Override public int getContentLength(){return body.length;}
                @Override public long getContentLengthLong(){return body.length;}
                @Override public ServletInputStream getInputStream(){
                    var input=new ByteArrayInputStream(body);
                    return new ServletInputStream(){
                        @Override public int read(){return input.read();}
                        @Override public int read(byte[] bytes,int offset,int length){return input.read(bytes,offset,length);}
                        @Override public boolean isFinished(){return input.available()==0;}
                        @Override public boolean isReady(){return true;}
                        @Override public void setReadListener(ReadListener listener){throw new IllegalStateException("Synchronous JSON API only");}
                    };
                }
                @Override public BufferedReader getReader(){return new BufferedReader(new InputStreamReader(getInputStream(),StandardCharsets.UTF_8));}
            },response);
        }finally{Arrays.fill(body,(byte)0);}
    }
    private void reject(HttpServletResponse response)throws IOException{
        response.setStatus(413);response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getOutputStream(),Api.error(Api.fault(413,"REQUEST_TOO_LARGE","입력 내용이 너무 길어요. 줄여서 다시 시도해 주세요.","CORRECT_INPUT")));
    }
}
