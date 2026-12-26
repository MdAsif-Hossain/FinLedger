package dev.finledger.common;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestObservability extends OncePerRequestFilter {
    private record Window(long minute,AtomicInteger count) {}
    private final ConcurrentHashMap<String,Window> windows=new ConcurrentHashMap<>();
    private final MeterRegistry meters;
    public RequestObservability(MeterRegistry meters) { this.meters=meters; }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws IOException,ServletException {
        String trace=UUID.randomUUID().toString(); MDC.put("traceId",trace);
        response.setHeader("X-Correlation-ID",trace);
        if(request.getRequestURI().startsWith("/api/")) response.setHeader("Cache-Control","no-store");
        String route=request.getRequestURI().startsWith("/api/v1/transfers")?"transfers":request.getRequestURI().startsWith("/api/v1/operations")?"operations":request.getRequestURI().startsWith("/api/v1/session")?"session":"other";
        long start=System.nanoTime(); Timer.Sample sample=Timer.start(meters);
        try {
            if("POST".equals(request.getMethod())) {
                if(request.getContentLengthLong()<0) { SecurityProblem.write(response,411,"LENGTH_REQUIRED","Send a Content-Length header for command requests."); return; }
                if(request.getContentLengthLong()>2*1048576) { SecurityProblem.write(response,413,"REQUEST_TOO_LARGE","Maximum request size is 2 MiB."); return; }
                long minute=System.currentTimeMillis()/60000;
                if(windows.size()>4096) windows.entrySet().removeIf(entry->entry.getValue().minute()<minute);
                String key=request.getRemoteAddr()+":"+(route.equals("session")?"login":"command");
                Window window=windows.compute(key,(ignored,current)->current==null || current.minute()!=minute?new Window(minute,new AtomicInteger()):current);
                if(window.count().incrementAndGet()>(route.equals("session")?120:1000)) { response.setHeader("Retry-After","60"); SecurityProblem.write(response,429,"RATE_LIMITED","Too many requests. Wait one minute before retrying."); return; }
            }
            chain.doFilter(request,response);
        } finally {
            sample.stop(Timer.builder("finledger.http.duration").tag("route",route).tag("status",Integer.toString(response.getStatus())).register(meters));
            if(request.getRequestURI().startsWith("/api/")) LoggerFactory.getLogger(RequestObservability.class).info("request_completed route={} status={} duration_ms={} trace_id={}",route,response.getStatus(),(System.nanoTime()-start)/1000000,trace);
            MDC.remove("traceId");
        }
    }
}
