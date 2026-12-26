package dev.finledger.risk;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RiskClient {
    public record Assessment(String result, Integer score, List<String> reasonCodes, String ruleVersion) {
        public boolean held() { return score==null || score>=60; }
    }
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofMillis(800)).build();
    private final URI uri;
    private final String token;
    private final ObjectMapper json;
    private final io.micrometer.core.instrument.MeterRegistry meters;
    public RiskClient(String url,String token,ObjectMapper json) { this(url,token,json,new io.micrometer.core.instrument.simple.SimpleMeterRegistry()); }
    @org.springframework.beans.factory.annotation.Autowired
    public RiskClient(@Value("${RISK_URL:http://127.0.0.1:8000}") String url,@Value("${RISK_TOKEN:}") String token,ObjectMapper json,io.micrometer.core.instrument.MeterRegistry meters) {
        URI base=URI.create(url);
        if (!"http".equals(base.getScheme()) || !Set.of("localhost","127.0.0.1","risk").contains(base.getHost()) || base.getUserInfo()!=null || base.getQuery()!=null)
            throw new IllegalArgumentException("Risk service must use a local address");
        this.uri=base.resolve("/risk/score"); this.token=token; this.json=json; this.meters=meters;
    }
    public Assessment score(BigDecimal amount,int recentCount) {
        long start=System.nanoTime();
        try {
            var request=HttpRequest.newBuilder(uri).timeout(Duration.ofMillis(800))
                .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("amountCents",amount.movePointRight(2).intValueExact(),"currency","EUR","recentOutgoingCount",recentCount)))).build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()!=200 || response.body().length()>4096) return unavailable();
            var body=json.readTree(response.body());
            if(body.size()!=3 || !body.path("score").isIntegralNumber() || !body.path("score").canConvertToInt() || !body.path("reasonCodes").isArray() || !"demo-v1".equals(body.path("ruleVersion").asText())) return unavailable();
            int score=body.path("score").asInt(-1);
            var reasons=new java.util.ArrayList<String>();
            for(var reason:body.path("reasonCodes")) {
                if(!reason.isTextual() || !Set.of("LARGE_AMOUNT","RECENT_VELOCITY").contains(reason.asText())) return unavailable();
                reasons.add(reason.asText());
            }
            int expected=(reasons.contains("LARGE_AMOUNT")?60:0)+(reasons.contains("RECENT_VELOCITY")?40:0);
            if(score<0 || score>100 || score!=expected || new java.util.HashSet<>(reasons).size()!=reasons.size()) return unavailable();
            return new Assessment("SCORED",score,List.copyOf(reasons),"demo-v1");
        } catch (InterruptedException ex) { Thread.currentThread().interrupt(); return unavailable(); }
        catch (Exception ex) { return unavailable(); }
        finally { meters.timer("finledger.risk.latency").record(System.nanoTime()-start,java.util.concurrent.TimeUnit.NANOSECONDS); }
    }
    private Assessment unavailable() { meters.counter("finledger.risk.unavailable").increment(); return new Assessment("UNAVAILABLE",null,List.of("RISK_UNAVAILABLE"),"unavailable"); }
}
