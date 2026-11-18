package com.internhub.system;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessResourceFailureException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SystemStatusControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final SystemStatusController controller = new SystemStatusController(jdbc);

    @Test
    void reportsHealthyDatabase() {
        when(jdbc.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
        var response = controller.status();
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).containsEntry("database", "UP");
    }

    @Test
    void reportsUnavailableWithoutLeakingDatabaseError() {
        when(jdbc.queryForObject("SELECT 1", Integer.class))
            .thenThrow(new DataAccessResourceFailureException("private connection details"));
        var response = controller.status();
        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody()).containsEntry("database", "DOWN");
        assertThat(response.getBody().toString()).doesNotContain("private");
    }
}
