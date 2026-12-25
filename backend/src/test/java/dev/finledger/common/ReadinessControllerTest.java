package dev.finledger.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

class ReadinessControllerTest {
    @Test void readinessReflectsDatabaseFailureAndRecoveryWithoutDiagnostics() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject("SELECT 1", Integer.class))
            .thenReturn(1).thenThrow(new DataAccessResourceFailureException("private detail"))
            .thenReturn(1);
        var controller = new ReadinessController(jdbc);
        assertThat(controller.readiness().getStatusCode().value()).isEqualTo(200);
        var failed = controller.readiness();
        assertThat(failed.getStatusCode().value()).isEqualTo(503);
        assertThat(failed.getBody()).containsEntry("status", "DOWN").hasSize(1);
        assertThat(controller.readiness().getStatusCode().value()).isEqualTo(200);
    }
}
