package io.github.jakartaboot.adapters;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Map;
import java.util.ServiceLoader;

import static org.assertj.core.api.Assertions.assertThat;

class RuntimeMatrixSpecificationTest {

    @ParameterizedTest(name = "Servidor: {0} -> Imagem Docker: {1}")
    @CsvSource({
            "PAYARA,       payara/server-full:7.2025.1-jdk21",
            "GLASSFISH,    eclipse/glassfish:8.0.0-jdk21",
            "TOMCAT,       tomcat:11.0-jdk21"
    })
    void deveGarantirContratoDePortabilidadeParaTodaAMatrizDeServidores(
            ServerType serverType,
            String dockerImage
    ) {
        assertThat(dockerImage).contains("21");

        ServerAdapter adapter = ServiceLoader.load(ServerAdapter.class).stream()
                .map(ServiceLoader.Provider::get)
                .filter(a -> a.supportedServer() == serverType)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Adaptador ausente para: " + serverType));

        DataSourceConfig portableConfig = new DataSourceConfig(
                "default",
                "java:app/jdbc/default",
                "jdbc:postgresql://postgres:5432/vendas",
                "app_user",
                "app_pass",
                "org.postgresql.Driver",
                "org.hibernate.dialect.PostgreSQLDialect",
                5,
                25,
                300_000L,
                10_000L
        );

        Map<String, String> translated = adapter.translatePoolProperties(portableConfig);
        assertThat(translated).isNotEmpty();
        assertThat(translated.values()).contains("jdbc:postgresql://postgres:5432/vendas");
    }
}
