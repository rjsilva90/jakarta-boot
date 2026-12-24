package io.github.jakartaboot.core.jdbc;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.api.ServerAdapter;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

public class DataSourceRegistry {

    @FunctionalInterface
    public interface JndiLookupFunction {
        Object lookup(String jndiName) throws NamingException;
    }

    private final Map<String, DataSourceConfig> configsByName;
    private final Map<String, DataSource> resolvedDataSources = new ConcurrentHashMap<>();
    private final JndiLookupFunction jndiLookup;
    private final ServerAdapter serverAdapter;

    public DataSourceRegistry() {
        this.configsByName = Map.of();
        this.serverAdapter = null;
        this.jndiLookup = null;
    }

    public DataSourceRegistry(List<DataSourceConfig> configs, ServerAdapter serverAdapter) {
        this(configs, serverAdapter, name -> new InitialContext().lookup(name));
    }

    DataSourceRegistry(List<DataSourceConfig> configs, ServerAdapter serverAdapter, JndiLookupFunction jndiLookup) {
        Map<String, DataSourceConfig> map = new LinkedHashMap<>();
        for (DataSourceConfig cfg : configs) {
            map.put(cfg.name(), cfg);
        }
        this.configsByName = Collections.unmodifiableMap(map);
        this.serverAdapter = serverAdapter;
        this.jndiLookup = jndiLookup;
    }

    public DataSource getDataSource(String name) {
        return resolvedDataSources.computeIfAbsent(name, this::resolveOrProvision);
    }

    public Optional<DataSourceConfig> getConfig(String name) {
        return Optional.ofNullable(configsByName.get(name));
    }

    public Collection<DataSourceConfig> getAllConfigs() {
        return configsByName.values();
    }

    public Map<String, String> getTranslatedPoolProperties(String name) {
        DataSourceConfig cfg = configsByName.get(name);
        if (cfg == null) {
            throw new JakartaBootException("DataSource não configurado: '" + name + "'");
        }
        if (serverAdapter == null) {
            return Map.of();
        }
        return serverAdapter.translatePoolProperties(cfg);
    }

    private DataSource resolveOrProvision(String name) {
        DataSourceConfig cfg = configsByName.get(name);
        if (cfg == null) {
            throw new JakartaBootException("Nenhum DataSource configurado com o nome: '" + name + "'");
        }

        // 1. Tenta localizar DataSource já provisionado pelo servidor no JNDI
        if (jndiLookup != null) {
            try {
                Object obj = jndiLookup.lookup(cfg.jndiName());
                if (obj instanceof DataSource ds) {
                    return ds;
                }
            } catch (NamingException ignored) {
                // Não provisionado previamente no JNDI; prossegue para criação automática
            }
        }

        // 2. Provisionamento automático via Driver JDBC (Zero-Config)
        DataSource autoDataSource = createJdbcDataSource(cfg);
        tryBindToJndi(cfg.jndiName(), autoDataSource);
        return autoDataSource;
    }

    private DataSource createJdbcDataSource(DataSourceConfig cfg) {
        try {
            Class.forName(cfg.driverClassName(), true, Thread.currentThread().getContextClassLoader());
        } catch (ClassNotFoundException e) {
            throw new JakartaBootException(
                    "Driver JDBC não encontrado no classpath para o DataSource '" + cfg.name() + "': " + cfg.driverClassName(), e
            );
        }
        return new DriverManagerDataSource(cfg);
    }

    private void tryBindToJndi(String jndiName, DataSource ds) {
        try {
            InitialContext ctx = new InitialContext();
            ctx.rebind(jndiName, ds);
        } catch (Exception ignored) {
            // Em ambientes de teste sem servidor JNDI gravável, mantém em memória no registry
        }
    }

    private static final class DriverManagerDataSource implements DataSource {
        private final DataSourceConfig config;
        private volatile PrintWriter logWriter;
        private volatile int loginTimeout;

        private DriverManagerDataSource(DataSourceConfig config) {
            this.config = config;
            this.loginTimeout = (int) Math.max(1, config.connectionTimeoutMs() / 1000L);
        }

        @Override
        public Connection getConnection() throws SQLException {
            return DriverManager.getConnection(config.url(), config.username(), config.password());
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return DriverManager.getConnection(config.url(), username, password);
        }

        @Override
        public PrintWriter getLogWriter() {
            return logWriter;
        }

        @Override
        public void setLogWriter(PrintWriter out) {
            this.logWriter = out;
        }

        @Override
        public void setLoginTimeout(int seconds) {
            this.loginTimeout = seconds;
            DriverManager.setLoginTimeout(seconds);
        }

        @Override
        public int getLoginTimeout() {
            return loginTimeout;
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException("DriverManagerDataSource não utiliza java.util.logging");
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            if (iface.isInstance(this)) {
                return iface.cast(this);
            }
            throw new SQLException("Não é possível converter para " + iface.getName());
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return iface.isInstance(this);
        }
    }
}
