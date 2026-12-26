package dev.finledger.common;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;

final class SecurityProblem {
    private static final ObjectMapper JSON=new ObjectMapper();
    private SecurityProblem() {}
    static void write(HttpServletResponse response,int status,String code,String detail) throws IOException {
        String trace=MDC.get("traceId");
        response.setStatus(status); response.setContentType("application/json"); response.setHeader("Cache-Control","no-store");
        JSON.writeValue(response.getOutputStream(),Map.of("status",status,"code",code,"detail",detail,"traceId",trace==null?UUID.randomUUID().toString():trace));
    }
}
