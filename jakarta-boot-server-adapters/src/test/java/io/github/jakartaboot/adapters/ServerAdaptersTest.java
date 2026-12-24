package io.github.jakartaboot.adapters;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

import static org.assertj.core.api.Assertions.assertThat;

class ServerAdaptersTest {

    private final DataSourceConfig sampleConfig = new DataSourceConfig(
            "default",
            "java:app/jdbc/default",
            "jdbc:postgresql://localhost:5432/vendas",
            "admin",
            "secret",
            "org.postgresql.Driver",
            "org.hibernate.dialect.PostgreSQLDialect",
            5,
            30,
            300_000L,
            15_000L
    );

    @Test
    void deveCarregarAdaptadoresViaServiceLoader() {
        List<ServerType> supported = ServiceLoader.load(ServerAdapter.class).stream()
                .map(p -> p.get().supportedServer())
                .toList();

        assertThat(supported).containsExactlyInAnyOrder(
                ServerType.WILDFLY,
                ServerType.PAYARA,
                ServerType.GLASSFISH,
                ServerType.OPEN_LIBERTY,
                ServerType.TOMCAT
        );
    }

    @Test
    void deveTraduzirPropriedadesParaWildFly() {
        WildFlyAdapter adapter = new WildFlyAdapter();
        Map<String, String> props = adapter.translatePoolProperties(sampleConfig);

        assertThat(props)
                .containsEntry("jndi-name", "java:app/jdbc/default")
                .containsEntry("driver-class", "org.postgresql.Driver")
                .containsEntry("min-pool-size", "5")
                .containsEntry("max-pool-size", "30")
                .containsEntry("idle-timeout-minutes", "5")
                .containsEntry("blocking-timeout-wait-millis", "15000");
    }

    @Test
    void deveTraduzirPropriedadesParaPayaraEGlassFish() {
        PayaraGlassFishAdapter payaraAdapter = new PayaraGlassFishAdapter();
        GlassFishAdapter glassFishAdapter = new GlassFishAdapter();

        assertThat(glassFishAdapter.supportedServer()).isEqualTo(ServerType.GLASSFISH);

        Map<String, String> props = payaraAdapter.translatePoolProperties(sampleConfig);
        assertThat(props)
                .containsEntry("jndi-name", "java:app/jdbc/default")
                .containsEntry("datasource-classname", "org.postgresql.Driver")
                .containsEntry("steady-pool-size", "5")
                .containsEntry("max-pool-size", "30")
                .containsEntry("idle-timeout-in-seconds", "300")
                .containsEntry("max-wait-time-in-millis", "15000");
    }

        @Test
    void deveTraduzirPropriedadesParaOpenLibertyETomcat() {
        OpenLibertyAdapter liberty = new OpenLibertyAdapter();
        Map<String, String> libertyProps = liberty.translatePoolProperties(sampleConfig);
        assertThat(libertyProps)
                .containsEntry("jndiName", "java:app/jdbc/default")
                .containsEntry("maxPoolSize", "30")
                .containsEntry("maxIdleTime", "300s")
                .containsEntry("connectionTimeout", "15s");

        TomcatAdapter tomcat = new TomcatAdapter();
        Map<String, String> tomcatProps = tomcat.translatePoolProperties(sampleConfig);
        assertThat(tomcatProps)
                .containsEntry("jdbcUrl", "jdbc:postgresql://localhost:5432/vendas")
                .containsEntry("maximumPoolSize", "30")
                .containsEntry("poolName", "JakartaBootPool-default");
    }

}
