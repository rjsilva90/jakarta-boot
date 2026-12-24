package io.github.jakartaboot.adapters;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;

import java.util.LinkedHashMap;
import java.util.Map;

public final class TomcatAdapter implements ServerAdapter {

    @Override
    public ServerType supportedServer() {
        return ServerType.TOMCAT;
    }

    @Override
    public Map<String, String> translatePoolProperties(DataSourceConfig config) {
        Map<String, String> props = new LinkedHashMap<>();
        props.put("jdbcUrl", config.url());
        props.put("driverClassName", config.driverClassName());
        props.put("username", config.username());
        props.put("password", config.password());
        props.put("minimumIdle", String.valueOf(config.minPoolSize()));
        props.put("maximumPoolSize", String.valueOf(config.maxPoolSize()));
        props.put("idleTimeout", String.valueOf(config.idleTimeoutMs()));
        props.put("connectionTimeout", String.valueOf(config.connectionTimeoutMs()));
        props.put("poolName", "JakartaBootPool-" + config.name());
        return Map.copyOf(props);
    }
}
