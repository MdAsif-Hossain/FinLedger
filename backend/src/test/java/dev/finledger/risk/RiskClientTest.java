package dev.finledger.risk;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import tools.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

class RiskClientTest {
    @Test void malformedUnknownVersionAndTimeoutFailClosed() throws Exception {
        for(String body:new String[]{"{}","{\"score\":0,\"reasonCodes\":[],\"ruleVersion\":\"unknown\"}","{\"score\":-1,\"reasonCodes\":[],\"ruleVersion\":\"demo-v1\"}","{\"score\":0,\"reasonCodes\":[\"UNKNOWN\"],\"ruleVersion\":\"demo-v1\"}","delay"}) {
            HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
            try(var executor=Executors.newVirtualThreadPerTaskExecutor()) {
                server.setExecutor(executor);
                server.createContext("/risk/score",exchange->{
                    try { if(body.equals("delay")) Thread.sleep(1200); } catch(InterruptedException ex) { Thread.currentThread().interrupt(); }
                    byte[] bytes=body.getBytes(StandardCharsets.UTF_8); exchange.sendResponseHeaders(200,bytes.length);
                    try(var out=exchange.getResponseBody()) { out.write(bytes); }
                }); server.start();
                var meters=new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
                var client=new RiskClient("http://127.0.0.1:"+server.getAddress().getPort(),"test-token",new ObjectMapper(),meters);
                var result=client.score(new BigDecimal("75.00"),0);
                assertThat(result.result()).isEqualTo("UNAVAILABLE"); assertThat(result.held()).isTrue();
                assertThat(meters.get("finledger.risk.unavailable").counter().count()).isEqualTo(1);
                assertThat(meters.get("finledger.risk.latency").timer().count()).isEqualTo(1);
            } finally { server.stop(0); }
        }
    }
}
