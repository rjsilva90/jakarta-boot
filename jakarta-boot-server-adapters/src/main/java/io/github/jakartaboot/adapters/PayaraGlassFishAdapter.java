package io.github.jakartaboot.adapters;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;

import java.util.LinkedHashMap;
import java.util.Map;

public class PayaraGlassFishAdapter implements ServerAdapter {

    private final ServerType targetServer;

    public PayaraGlassFishAdapter() {
        this(ServerType.PAYARA);
    }

    protected PayaraGlassFishAdapter(ServerType targetServer) {
        this.targetServer = targetServer;
    }

    @Override
    public ServerType supportedServer() {
        return targetServer;
    }

    @Override
    public Map<String, String> translatePoolProperties(DataSourceConfig config) {
        Map<String, String> props = new LinkedHashMap<>();
        props.put("jndi-name", config.jndiName());
        props.put("datasource-classname", config.driverClassName());
        props.put("URL", config.url());
        props.put("User", config.username());
        props.put("Password", config.password());
        props.put("steady-pool-size", String.valueOf(config.minPoolSize()));
        props.put("max-pool-size", String.valueOf(config.maxPoolSize()));
        // GlassFish/Payara usa segundos para idle-timeout-in-seconds e max-wait-time-in-millis
        long idleSeconds = Math.max(1, config.idleTimeoutMs() / 1_000L);
        props.put("idle-timeout-in-seconds", String.valueOf(idleSeconds));
        props.put("max-wait-time-in-millis", String.valueOf(config.connectionTimeoutMs()));
        props.put("is-connection-validation-required", "true");
        props.put("connection-validation-method", "auto-commit");
        return Map.copyOf(props);
    }
}
