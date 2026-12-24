package io.github.jakartaboot.core.config;

import io.github.jakartaboot.api.JakartaBootException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.*;

class BootConfigurationTest {

    @Test
    void deveRespeitarHierarquiaDeSobrescritaEPerfis() {
        ClassLoader mockLoader = new ClassLoader() {
            @Override
            public InputStream getResourceAsStream(String name) {
                return switch (name) {
                    case "application.properties" -> stream("""
                            jakarta.profiles.active=prod
                            jakarta.datasource.url=jdbc:h2:mem:base
                            jakarta.datasource.username=baseUser
                            jakarta.datasource.password=basePass
                            jakarta.jpa.show-sql=true
                            """);
                    case "application-prod.properties" -> stream("""
                            jakarta.datasource.url=jdbc:postgresql://prod-db:5432/app
                            jakarta.datasource.username=prodUser
                            """);
                    default -> null;
                };
            }
        };

        Map<String, String> env = Map.of(
                "JAKARTA_DATASOURCE_USERNAME", "envUser",
                "JAKARTA_DATASOURCE_PASSWORD", "envPass"
        );

        Properties sysProps = new Properties();
        sysProps.setProperty("jakarta.datasource.password", "sysPropPass");

        BootConfiguration config = new BootConfiguration(sysProps, env, mockLoader);

        assertThat(config.getActiveProfiles()).containsExactly("prod");
        // Sobrescrito pelo profile 'prod'
        assertThat(config.getString("jakarta.datasource.url")).contains("jdbc:postgresql://prod-db:5432/app");
        // Sobrescrito por ENV
        assertThat(config.getString("jakarta.datasource.username")).contains("envUser");
        // Sobrescrito por System Property (maior prioridade)
        assertThat(config.getString("jakarta.datasource.password")).contains("sysPropPass");
        // Mantido do arquivo base
        assertThat(config.getBoolean("jakarta.jpa.show-sql", false)).isTrue();
    }

    @Test
    void deveLancarExcecaoQuandoTipoNumericoForInvalido() {
        Properties sysProps = new Properties();
        sysProps.setProperty("jakarta.datasource.pool.max-size", "nao-e-numero");

        BootConfiguration config = new BootConfiguration(sysProps, Map.of(), null);

        assertThatThrownBy(() -> config.getInt("jakarta.datasource.pool.max-size", 10))
                .isInstanceOf(JakartaBootException.class)
                .hasMessageContaining("jakarta.datasource.pool.max-size");
    }

    private InputStream stream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }
}
