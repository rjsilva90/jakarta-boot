package io.github.jakartaboot.core.health;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.core.jdbc.DataSourceRegistry;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HealthCheckEvaluatorTest {

    @Test
    void shouldReportUpWhenAllNamedDataSourcesAreHealthy() throws Exception {
        DataSourceRegistry registry = mock(DataSourceRegistry.class);
        DataSourceConfig defaultCfg = mockConfig("default");
        DataSourceConfig analyticsCfg = mockConfig("analytics");
        DataSource defaultDs = mockHealthyDataSource();
        DataSource analyticsDs = mockHealthyDataSource();

        when(registry.getAllConfigs()).thenReturn(List.of(defaultCfg, analyticsCfg));
        when(registry.getDataSource("default")).thenReturn(defaultDs);
        when(registry.getDataSource("analytics")).thenReturn(analyticsDs);

        HealthCheckEvaluator evaluator = new HealthCheckEvaluator(registry);
        HealthCheckEvaluator.HealthReport readiness = evaluator.checkReadiness();

        assertThat(readiness.up()).isTrue();
        assertThat(readiness.details())
                .containsEntry("datasource.default", "UP")
                .containsEntry("datasource.analytics", "UP");
        assertThat(readiness.toJson()).contains("\"status\":\"UP\"");
    }

    @Test
    void shouldReportDownWhenAnyNamedDataSourceFails() throws Exception {
        DataSourceRegistry registry = mock(DataSourceRegistry.class);
        DataSourceConfig defaultCfg = mockConfig("default");
        DataSourceConfig brokenCfg = mockConfig("broken");
        DataSource defaultDs = mockHealthyDataSource();
        DataSource brokenDs = mock(DataSource.class);
        when(brokenDs.getConnection()).thenThrow(new SQLException("Connection refused"));

        when(registry.getAllConfigs()).thenReturn(List.of(defaultCfg, brokenCfg));
        when(registry.getDataSource("default")).thenReturn(defaultDs);
        when(registry.getDataSource("broken")).thenReturn(brokenDs);

        HealthCheckEvaluator evaluator = new HealthCheckEvaluator(registry);
        HealthCheckEvaluator.HealthReport readiness = evaluator.checkReadiness();

        assertThat(readiness.up()).isFalse();
        assertThat(readiness.details())
                .containsEntry("datasource.default", "UP")
                .containsEntry("datasource.broken", "DOWN");
        assertThat(readiness.toJson()).contains("\"status\":\"DOWN\"");
    }

    private DataSourceConfig mockConfig(String name) {
        DataSourceConfig cfg = mock(DataSourceConfig.class);
        when(cfg.name()).thenReturn(name);
        return cfg;
    }

    private DataSource mockHealthyDataSource() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        when(ds.getConnection()).thenReturn(conn);
        when(conn.isValid(2)).thenReturn(true);
        return ds;
    }
}
