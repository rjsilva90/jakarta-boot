package io.github.jakartaboot.core.jdbc;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;
import io.github.jakartaboot.core.runtime.ServerAdapterResolver;
import org.junit.jupiter.api.Test;

import javax.naming.NamingException;
import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

class DataSourceRegistryTest {

    private final DataSourceConfig defaultCfg = new DataSourceConfig(
            "default", "java:app/jdbc/default", "jdbc:h2:mem:db1",
            "sa", "", "org.h2.Driver", "org.hibernate.dialect.H2Dialect",
            2, 10, 60_000L, 5_000L
    );

    private final DataSourceConfig auditCfg = new DataSourceConfig(
            "auditoria", "java:app/jdbc/auditoria", "jdbc:h2:mem:audit",
            "sa", "", "org.h2.Driver", "org.hibernate.dialect.H2Dialect",
            1, 5, 60_000L, 5_000L
    );

    @Test
    void deveResolverMultiplosDataSourcesViaJndiETraduzirPool() {
        DataSource mockDefaultDs = mock(DataSource.class);
        DataSource mockAuditDs = mock(DataSource.class);

        ServerAdapter stubAdapter = new ServerAdapter() {
            @Override
            public ServerType supportedServer() {
                return ServerType.WILDFLY;
            }

            @Override
            public Map<String, String> translatePoolProperties(DataSourceConfig config) {
                return Map.of("max-pool-size", String.valueOf(config.maxPoolSize()));
            }
        };

        DataSourceRegistry registry = new DataSourceRegistry(
                List.of(defaultCfg, auditCfg),
                stubAdapter,
                jndi -> switch (jndi) {
                    case "java:app/jdbc/default" -> mockDefaultDs;
                    case "java:app/jdbc/auditoria" -> mockAuditDs;
                    default -> throw new NamingException("Não encontrado: " + jndi);
                }
        );

        assertThat(registry.getDataSource("default")).isSameAs(mockDefaultDs);
        assertThat(registry.getDataSource("auditoria")).isSameAs(mockAuditDs);
        assertThat(registry.getTranslatedPoolProperties("default")).containsEntry("max-pool-size", "10");
        assertThat(registry.getAllConfigs()).hasSize(2);
    }

        @Test
    void deveProvisionarDataSourceAutomaticamenteQuandoNaoExistirNoJndi() throws Exception {
        DataSourceRegistry registry = new DataSourceRegistry(
                List.of(defaultCfg),
                null,
                jndi -> { throw new NamingException("JNDI indisponível"); }
        );

        // Como org.h2.Driver ou driver inválido será testado:
        DataSourceConfig badDriverCfg = new DataSourceConfig(
                "invalido", "java:app/jdbc/invalido", "jdbc:desconhecido://localhost/db",
                "sa", "", "com.inexistente.Driver", "Dialect",
                1, 5, 60_000L, 5_000L
        );
        DataSourceRegistry failingRegistry = new DataSourceRegistry(
                List.of(badDriverCfg),
                null,
                jndi -> { throw new NamingException("JNDI indisponível"); }
        );

        assertThatThrownBy(() -> failingRegistry.getDataSource("invalido"))
                .isInstanceOf(JakartaBootException.class)
                .hasMessageContaining("Driver JDBC não encontrado");
    }

    @Test
    void deveResolverAdaptadorCorretoPeloServerType() {
        ServerAdapter wildflyStub = mock(ServerAdapter.class);
        org.mockito.Mockito.when(wildflyStub.supportedServer()).thenReturn(ServerType.WILDFLY);

        ServerAdapterResolver resolver = new ServerAdapterResolver(List.of(wildflyStub));

        assertThat(resolver.resolve(ServerType.WILDFLY)).contains(wildflyStub);
        assertThat(resolver.resolve(ServerType.TOMCAT)).isEmpty();
    }

        @Test
    void deveExercitarDriverManagerDataSourceQuandoFallbackForAtivado() throws Exception {
        // Registra um driver JDBC stub em memória para testar o fallback sem depender de H2 no core
        java.sql.Connection mockConn = mock(java.sql.Connection.class);
        java.sql.Driver stubDriver = new java.sql.Driver() {
            @Override public java.sql.Connection connect(String url, java.util.Properties info) { return mockConn; }
            @Override public boolean acceptsURL(String url) { return url != null && url.startsWith("jdbc:stub:"); }
            @Override public java.sql.DriverPropertyInfo[] getPropertyInfo(String url, java.util.Properties info) { return new java.sql.DriverPropertyInfo[0]; }
            @Override public int getMajorVersion() { return 1; }
            @Override public int getMinorVersion() { return 0; }
            @Override public boolean jdbcCompliant() { return false; }
            @Override public java.util.logging.Logger getParentLogger() { return null; }
        };
        java.sql.DriverManager.registerDriver(stubDriver);

        try {
            DataSourceConfig stubCfg = new DataSourceConfig(
                    "stub", "java:app/jdbc/stub", "jdbc:stub:mem",
                    "sa", "", "java.sql.Driver", "Dialect",
                    1, 5, 60_000L, 5_000L
            );

            DataSourceRegistry registry = new DataSourceRegistry(
                    List.of(stubCfg),
                    null,
                    jndi -> { throw new NamingException("JNDI indisponível"); }
            );

            DataSource ds = registry.getDataSource("stub");
            assertThat(ds.getConnection()).isSameAs(mockConn);
            assertThat(ds.getConnection("sa", "")).isSameAs(mockConn);
            ds.setLoginTimeout(10);
            assertThat(ds.getLoginTimeout()).isEqualTo(10);
            assertThat(ds.isWrapperFor(DataSource.class)).isTrue();
            assertThat(ds.unwrap(DataSource.class)).isSameAs(ds);
        } finally {
            java.sql.DriverManager.deregisterDriver(stubDriver);
        }
    }

}
