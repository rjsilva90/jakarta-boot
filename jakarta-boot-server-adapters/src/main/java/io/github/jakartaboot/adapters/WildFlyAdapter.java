package io.github.jakartaboot.adapters;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;

import java.util.LinkedHashMap;
import java.util.Map;

public final class WildFlyAdapter implements ServerAdapter {

    @Override
    public ServerType supportedServer() {
        return ServerType.WILDFLY;
    }

    @Override
    public Map<String, String> translatePoolProperties(DataSourceConfig config) {
        Map<String, String> props = new LinkedHashMap<>();
        props.put("jndi-name", config.jndiName());
        props.put("driver-class", config.driverClassName());
        props.put("connection-url", config.url());
        props.put("user-name", config.username());
        props.put("password", config.password());
        props.put("min-pool-size", String.valueOf(config.minPoolSize()));
        props.put("max-pool-size", String.valueOf(config.maxPoolSize()));
        // WildFly IronJacamar usa minutos para idle-timeout-minutes
        long idleMinutes = Math.max(1, config.idleTimeoutMs() / 60_000L);
        props.put("idle-timeout-minutes", String.valueOf(idleMinutes));
        props.put("blocking-timeout-wait-millis", String.valueOf(config.connectionTimeoutMs()));
        props.put("validate-on-match", "true");
        return Map.copyOf(props);
    }
}
