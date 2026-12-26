package dev.finledger.common;

import static org.assertj.core.api.Assertions.*;
import java.util.concurrent.atomic.AtomicBoolean;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestObservabilityTest {
    @Test void rejectsUnboundedAndOversizedCommandsBeforeDispatchAndRecordsSafeMetrics() throws Exception {
        var registry=new SimpleMeterRegistry();
        var filter=new RequestObservability(registry);
        for(int size:new int[]{-1,2*1048576+1,2}) {
            var request=new MockHttpServletRequest("POST","/api/v1/transfers");
            if(size>=0) request.setContent(new byte[size]);
            var response=new MockHttpServletResponse();
            var dispatched=new AtomicBoolean();
            filter.doFilter(request,response,(req,res)->dispatched.set(true));
            assertThat(dispatched.get()).isEqualTo(size==2);
            assertThat(response.getStatus()).isEqualTo(size<0?411:size>2?413:200);
            assertThat(response.getHeader("X-Correlation-ID")).isNotBlank();
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        }
        assertThat(registry.get("finledger.http.duration").tag("route","transfers").tag("status","413").timer().count()).isEqualTo(1);
    }
}
