package io.github.jakartaboot.adapters;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;

import java.util.LinkedHashMap;
import java.util.Map;

public final class OpenLibertyAdapter implements ServerAdapter {

    @Override
    public ServerType supportedServer() {
        return ServerType.OPEN_LIBERTY;
    }

    @Override
    public Map<String, String> translatePoolProperties(DataSourceConfig config) {
        Map<String, String> props = new LinkedHashMap<>();
        props.put("jndiName", config.jndiName());
        props.put("driverClassName", config.driverClassName());
        props.put("URL", config.url());
        props.put("user", config.username());
        props.put("password", config.password());
        props.put("minPoolSize", String.valueOf(config.minPoolSize()));
        props.put("maxPoolSize", String.valueOf(config.maxPoolSize()));
        // Liberty usa segundos com sufixo 's' (ex: 300s) para maxIdleTime e connectionTimeout
        long idleSeconds = Math.max(1, config.idleTimeoutMs() / 1_000L);
        long connTimeoutSeconds = Math.max(1, config.connectionTimeoutMs() / 1_000L);
        props.put("maxIdleTime", idleSeconds + "s");
        props.put("connectionTimeout", connTimeoutSeconds + "s");
        props.put("validationTimeout", "5s");
        return Map.copyOf(props);
    }
}
