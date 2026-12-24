package io.github.jakartaboot.core.jdbc;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;

import java.util.*;

public final class DataSourceConfigParser {

    private static final String PREFIX = "jakarta.datasource.";
    private static final Set<String> RESERVED_KEYS = Set.of(
            "url", "username", "password", "driver-class-name", "dialect", "jndi-name", "pool"
    );

    private DataSourceConfigParser() {}

    public static List<DataSourceConfig> parseAll(BootConfiguration config) {
        List<DataSourceConfig> result = new ArrayList<>();

        // 1. Verifica DataSource padrão (jakarta.datasource.url)
        if (config.getString(PREFIX + "url").isPresent()) {
            result.add(parseSingle("default", PREFIX, config));
        }

        // 2. Descobre DataSources nomeados (jakarta.datasource.<nome>.url)
        Set<String> namedDataSources = new LinkedHashSet<>();
        for (String key : config.getKeysWithPrefix(PREFIX)) {
            String remainder = key.substring(PREFIX.length());
            int dotIndex = remainder.indexOf('.');
            if (dotIndex > 0) {
                String candidateName = remainder.substring(0, dotIndex);
                if (!RESERVED_KEYS.contains(candidateName)) {
                    namedDataSources.add(candidateName);
                }
            }
        }

        for (String name : namedDataSources) {
            result.add(parseSingle(name, PREFIX + name + ".", config));
        }

        return Collections.unmodifiableList(result);
    }

    private static DataSourceConfig parseSingle(String name, String basePrefix, BootConfiguration config) {
        String url = config.getString(basePrefix + "url")
                .orElseThrow(() -> new JakartaBootException("URL obrigatória ausente para DataSource '" + name + "' (" + basePrefix + "url)"));

        String username = config.getString(basePrefix + "username", "");
        String password = config.getString(basePrefix + "password", "");

        String explicitDriver = config.getString(basePrefix + "driver-class-name").orElse(null);
        String explicitDialect = config.getString(basePrefix + "dialect").orElse(null);

        String driver = explicitDriver;
        String dialect = explicitDialect;

        if (driver == null || dialect == null) {
            JdbcDriverInference.DatabaseMetadata inferred = JdbcDriverInference.inferFromUrl(url);
            if (driver == null) driver = inferred.driverClassName();
            if (dialect == null) dialect = inferred.dialect();
        }

        String defaultJndi = "java:app/jdbc/" + name;
        String jndiName = config.getString(basePrefix + "jndi-name", defaultJndi);

        int minSize = config.getInt(basePrefix + "pool.min-size", 5);
        int maxSize = config.getInt(basePrefix + "pool.max-size", 20);
        long idleTimeout = config.getLong(basePrefix + "pool.idle-timeout", 300_000L);
        long connTimeout = config.getLong(basePrefix + "pool.connection-timeout", 30_000L);

        if (minSize < 0 || maxSize < 1 || minSize > maxSize) {
            throw new JakartaBootException("Configuração de pool inválida para DataSource '" + name + "': min-size=" + minSize + ", max-size=" + maxSize);
        }

        return new DataSourceConfig(
                name, jndiName, url, username, password,
                driver, dialect, minSize, maxSize, idleTimeout, connTimeout
        );
    }
}
