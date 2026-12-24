package io.github.jakartaboot.core.migration;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

class DatabaseMigrationRunnerTest {

    private final DataSourceConfig sampleCfg = new DataSourceConfig(
            "default", "java:app/jdbc/default", "jdbc:h2:mem:migdb",
            "sa", "", "org.h2.Driver", "org.hibernate.dialect.H2Dialect",
            1, 5, 60_000L, 5_000L
    );

    @Test
    void deveExecutarFlywayQuandoDetectadoNoClasspath() {
        AtomicBoolean flywayRan = new AtomicBoolean(false);
        AtomicBoolean liquibaseRan = new AtomicBoolean(false);

        DatabaseMigrationRunner runner = new DatabaseMigrationRunner(
                "org.flywaydb.core.Flyway"::equals,
                (cfg, ds, boot) -> flywayRan.set(true),
                (cfg, ds, boot) -> liquibaseRan.set(true)
        );

        BootConfiguration config = createConfig(new Properties());
        runner.runMigrations(List.of(sampleCfg), name -> mock(DataSource.class), config);

        assertThat(flywayRan).isTrue();
        assertThat(liquibaseRan).isFalse();
    }

    @Test
    void deveRespeitarFlagParaDesativarFlyway() {
        AtomicBoolean flywayRan = new AtomicBoolean(false);

        DatabaseMigrationRunner runner = new DatabaseMigrationRunner(
                "org.flywaydb.core.Flyway"::equals,
                (cfg, ds, boot) -> flywayRan.set(true),
                (cfg, ds, boot) -> {}
        );

        Properties props = new Properties();
        props.setProperty("jakarta.flyway.enabled", "false");

        runner.runMigrations(List.of(sampleCfg), name -> mock(DataSource.class), createConfig(props));
        assertThat(flywayRan).isFalse();
    }

    @Test
    void deveExecutarLiquibaseELancarExcecaoEmCasoDeErro() {
        DatabaseMigrationRunner runner = new DatabaseMigrationRunner(
                "liquibase.Liquibase"::equals,
                (cfg, ds, boot) -> {},
                (cfg, ds, boot) -> { throw new IllegalStateException("Checksum inválido"); }
        );

        assertThatThrownBy(() -> runner.runMigrations(List.of(sampleCfg), name -> mock(DataSource.class), createConfig(new Properties())))
                .isInstanceOf(JakartaBootException.class)
                .hasMessageContaining("Checksum inválido");
    }

    private BootConfiguration createConfig(Properties props) {
        try {
            var constructor = BootConfiguration.class.getDeclaredConstructor(Properties.class, Map.class, ClassLoader.class);
            constructor.setAccessible(true);
            return constructor.newInstance(props, Map.of(), null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
