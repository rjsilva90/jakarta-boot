package io.github.jakartaboot.core.health;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.jdbc.DataSourceRegistry;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Avalia a prontidão (readiness) e vivacidade (liveness) da aplicação verificando
 * todos os DataSources registrados no {@link DataSourceRegistry} com cache TTL (RF03, RF07, RNF05).
 */
public class HealthCheckEvaluator {

    private final DataSourceRegistry dataSourceRegistry;
    private final Duration cacheTtl;
    private final Clock clock;

    private volatile HealthReport cachedReadiness;
    private volatile Instant cacheExpiresAt = Instant.EPOCH;

    public HealthCheckEvaluator() {
        this(new DataSourceRegistry(), new BootConfiguration(), Clock.systemUTC());
    }

    public HealthCheckEvaluator(DataSourceRegistry dataSourceRegistry) {
        this(dataSourceRegistry, new BootConfiguration(), Clock.systemUTC());
    }

    public HealthCheckEvaluator(DataSourceRegistry dataSourceRegistry, BootConfiguration config) {
        this(dataSourceRegistry, config, Clock.systemUTC());
    }

    HealthCheckEvaluator(DataSourceRegistry dataSourceRegistry, BootConfiguration config, Clock clock) {
        this.dataSourceRegistry = dataSourceRegistry;
        this.cacheTtl = parseDuration(config.getString("jakarta.health.cache-ttl", "5s"));
        this.clock = clock;
    }

    public HealthReport checkLiveness() {
        return new HealthReport(true, Map.of("application", "UP"));
    }

    public HealthReport checkReadiness() {
        Instant now = clock.instant();
        HealthReport current = cachedReadiness;
        if (current != null && !cacheTtl.isZero() && now.isBefore(cacheExpiresAt)) {
            return current;
        }

        HealthReport evaluated = evaluateReadinessNow();
        if (!cacheTtl.isZero()) {
            this.cachedReadiness = evaluated;
            this.cacheExpiresAt = now.plus(cacheTtl);
        }
        return evaluated;
    }

    private HealthReport evaluateReadinessNow() {
        Collection<DataSourceConfig> configs = dataSourceRegistry.getAllConfigs();
        if (configs == null || configs.isEmpty()) {
            return new HealthReport(true, Map.of("datasource", "NONE"));
        }

        Map<String, String> details = new LinkedHashMap<>();
        boolean allUp = true;

        for (DataSourceConfig cfg : configs) {
            String dsName = cfg.name();
            boolean valid = isDataSourceHealthy(dsName);
            details.put("datasource." + dsName, valid ? "UP" : "DOWN");
            if (!valid) {
                allUp = false;
            }
        }

        return new HealthReport(allUp, Map.copyOf(details));
    }

    private boolean isDataSourceHealthy(String dsName) {
        try {
            DataSource ds = dataSourceRegistry.getDataSource(dsName);
            if (ds == null) {
                return false;
            }
            try (Connection conn = ds.getConnection()) {
                return conn != null && conn.isValid(2);
            }
        } catch (Exception e) {
            return false;
        }
    }

    static Duration parseDuration(String raw) {
        if (raw == null || raw.isBlank()) {
            return Duration.ofSeconds(5);
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        try {
            if (trimmed.endsWith("ms")) {
                return Duration.ofMillis(Long.parseLong(trimmed.substring(0, trimmed.length() - 2)));
            }
            if (trimmed.endsWith("s")) {
                return Duration.ofSeconds(Long.parseLong(trimmed.substring(0, trimmed.length() - 1)));
            }
            if (trimmed.endsWith("m")) {
                return Duration.ofMinutes(Long.parseLong(trimmed.substring(0, trimmed.length() - 1)));
            }
            return Duration.ofMillis(Long.parseLong(trimmed));
        } catch (NumberFormatException e) {
            return Duration.ofSeconds(5);
        }
    }

    public record HealthReport(boolean up, Map<String, String> details) {
        public String toJson() {
            StringBuilder sb = new StringBuilder("{\"status\":\"").append(up ? "UP" : "DOWN").append("\"");
            if (details != null && !details.isEmpty()) {
                sb.append(",\"checks\":{");
                int i = 0;
                for (Map.Entry<String, String> entry : details.entrySet()) {
                    if (i++ > 0) {
                        sb.append(',');
                    }
                    sb.append('"').append(entry.getKey()).append("\":\"").append(entry.getValue()).append('"');
                }
                sb.append('}');
            }
            sb.append('}');
            return sb.toString();
        }
    }
}
