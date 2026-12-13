package com.digitalzoo.security;

import com.digitalzoo.config.CorsProperties;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.filter.OncePerRequestFilter;

public class AuthRequestGuard extends OncePerRequestFilter {
    private final AuthSettings settings; private final CorsProperties cors;
    private final ConcurrentHashMap<String,Bucket> buckets=new ConcurrentHashMap<>();
    private record Bucket(long minute,int count) { }
    public AuthRequestGuard(AuthSettings settings,CorsProperties cors) { this.settings=settings; this.cors=cors; }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        String path=request.getRequestURI();
        if(request.getMethod().equals("POST")&&path.startsWith("/api/v1/auth/")) {
            String origin=request.getHeader("Origin");
            boolean cookieAction=path.endsWith("/refresh")||path.endsWith("/logout");
            if((cookieAction&&(origin==null||!cors.allowedOrigins().contains(origin)))||(origin!=null&&!cors.allowedOrigins().contains(origin))) {
                reject(response,403,"ORIGIN_REJECTED"); return;
            }
            long minute=System.currentTimeMillis()/60000;
            if(buckets.size()>10000) buckets.entrySet().removeIf(e->e.getValue().minute()<minute);
            String key=request.getRemoteAddr()+":"+path;
            if(buckets.size()>=10000&&!buckets.containsKey(key)) { reject(response,429,"RATE_LIMITED"); return; }
            Bucket bucket=buckets.compute(key,(k,old)->old==null||old.minute()!=minute?new Bucket(minute,1):new Bucket(minute,old.count()+1));
            if(bucket.count()>settings.requestsPerMinute()) { response.setHeader("Retry-After","60"); reject(response,429,"RATE_LIMITED"); return; }
        }
        chain.doFilter(request,response);
    }
    private void reject(HttpServletResponse response,int status,String code) throws IOException {
        response.setStatus(status); response.setContentType("application/problem+json");
        response.getWriter().write("{\"status\":"+status+",\"title\":\"Request rejected\",\"code\":\""+code+"\"}");
    }
}
