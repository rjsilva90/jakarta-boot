package io.github.jakartaboot.core.jpa;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.jdbc.DataSourceRegistry;
import io.github.jakartaboot.core.migration.DatabaseMigrationRunner;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.spi.PersistenceUnitTransactionType;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class JpaAndPersistenceUnitTest {

    private final DataSourceConfig defaultCfg = new DataSourceConfig(
            "default", "java:app/jdbc/default", "jdbc:postgresql://localhost:5432/vendas",
            "admin", "123", "org.postgresql.Driver", "org.hibernate.dialect.PostgreSQLDialect",
            5, 20, 60_000L, 10_000L);

    @Test
    void deveMapearPropriedadesJpaCorretamente() {
        Properties props = new Properties();
        props.setProperty("jakarta.jpa.ddl-auto", "create-drop");
        props.setProperty("jakarta.jpa.show-sql", "true");

        Map<String, Object> mapped = JpaPropertiesMapper.mapJpaProperties(defaultCfg, createConfig(props));

        assertThat(mapped)
                .containsEntry("jakarta.persistence.schema-generation.database.action", "drop-and-create")
                .containsEntry("jakarta.persistence.jdbc.url", "jdbc:postgresql://localhost:5432/vendas")
                .containsEntry("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .containsEntry("hibernate.show_sql", "true");
    }

    @Test
    void deveRejeitarValorInvalidoDeDdlAuto() {
        Properties props = new Properties();
        props.setProperty("jakarta.jpa.ddl-auto", "invalid-mode");

        assertThatThrownBy(() -> JpaPropertiesMapper.mapJpaProperties(defaultCfg, createConfig(props)))
                .isInstanceOf(JakartaBootException.class)
                .hasMessageContaining("Valor inválido para 'jakarta.jpa.ddl-auto'");
    }

    @Test
    void deveExecutarMigrationsAntesDeCriarEntityManagerFactory() {
        List<String> executionOrder = new ArrayList<>();

        DataSource mockDs = mock(DataSource.class);
        DataSourceRegistry mockRegistry = mock(DataSourceRegistry.class);
        when(mockRegistry.getAllConfigs()).thenReturn(List.of(defaultCfg));
        when(mockRegistry.getConfig("default")).thenReturn(java.util.Optional.of(defaultCfg));
        when(mockRegistry.getDataSource("default")).thenReturn(mockDs);

        DatabaseMigrationRunner migrationRunner = new DatabaseMigrationRunner(
                c -> true,
                (cfg, ds, boot) -> executionOrder.add("MIGRATION"),
                (cfg, ds, boot) -> {
                });

        EntityManagerFactory mockEmf = mock(EntityManagerFactory.class);
        when(mockEmf.isOpen()).thenReturn(true);

        try (PersistenceUnitManager manager = new PersistenceUnitManager(
                mockRegistry,
                createConfig(new Properties()),
                migrationRunner,
                List.of("com.exemplo.Produto"),
                (info, props) -> {
                    executionOrder.add("CREATE_EMF");
                    assertThat(info.getPersistenceUnitName()).isEqualTo("default");
                    assertThat(info.getTransactionType()).isEqualTo(PersistenceUnitTransactionType.JTA);
                    assertThat(info.getJtaDataSource()).isSameAs(mockDs);
                    assertThat(info.getManagedClassNames()).containsExactly("com.exemplo.Produto");
                    return mockEmf;
                })) {
            EntityManagerFactory emf = manager.getEntityManagerFactory("default");
            assertThat(emf).isSameAs(mockEmf);
            assertThat(executionOrder).containsExactly("MIGRATION", "CREATE_EMF");
        }

        verify(mockEmf).close();
    }

    private BootConfiguration createConfig(Properties props) {
        try {
            var constructor = BootConfiguration.class.getDeclaredConstructor(Properties.class, Map.class,
                    ClassLoader.class);
            constructor.setAccessible(true);
            return constructor.newInstance(props, Map.of(), null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void deveValidarTodosOsMetodosDeDynamicPersistenceUnitInfo() {
        DataSource mockDs = mock(DataSource.class);
        Properties props = new Properties();
        props.setProperty("jakarta.persistence.jdbc.url", "jdbc:h2:mem:test");

        DynamicPersistenceUnitInfo info = new DynamicPersistenceUnitInfo(
                "default", mockDs, false, List.of("com.exemplo.Item"), props, getClass().getClassLoader());

        assertThat(info.getPersistenceProviderClassName()).isNull();
        assertThat(info.getTransactionType()).isEqualTo(PersistenceUnitTransactionType.RESOURCE_LOCAL);
        assertThat(info.getJtaDataSource()).isNull();
        assertThat(info.getNonJtaDataSource()).isSameAs(mockDs);
        assertThat(info.getMappingFileNames()).isEmpty();
        assertThat(info.getJarFileUrls()).isEmpty();
        assertThat(info.excludeUnlistedClasses()).isTrue();
        assertThat(info.getSharedCacheMode()).isEqualTo(jakarta.persistence.SharedCacheMode.UNSPECIFIED);
        assertThat(info.getValidationMode()).isEqualTo(jakarta.persistence.ValidationMode.AUTO);
        assertThat(info.getProperties()).containsEntry("jakarta.persistence.jdbc.url", "jdbc:h2:mem:test");
        assertThat(info.getPersistenceXMLSchemaVersion()).isEqualTo("3.2");
        assertThat(info.getClassLoader()).isNotNull();
        assertThat(info.getNewTempClassLoader()).isNotNull();
        assertThat(info.getQualifierAnnotationNames()).isEmpty();
        assertThat(info.getScopeAnnotationName()).isNull();
        info.addTransformer(null);
    }

    @Test
    void deveFalharQuandoUnidadeDePersistenciaNaoExistirOuSemProvider() {
        DataSourceRegistry mockRegistry = mock(DataSourceRegistry.class);
        when(mockRegistry.getAllConfigs()).thenReturn(List.of());
        when(mockRegistry.getConfig("inexistente")).thenReturn(java.util.Optional.empty());

        try (PersistenceUnitManager manager = new PersistenceUnitManager(
                mockRegistry, createConfig(new Properties()), List.of())) {
            assertThatThrownBy(() -> manager.getEntityManagerFactory("inexistente"))
                    .isInstanceOf(JakartaBootException.class)
                    .hasMessageContaining("Unidade de persistência desconhecida");
        }

        when(mockRegistry.getConfig("default")).thenReturn(java.util.Optional.of(defaultCfg));
        when(mockRegistry.getDataSource("default")).thenReturn(mock(DataSource.class));

        try (PersistenceUnitManager managerSemProvider = new PersistenceUnitManager(
                mockRegistry, createConfig(new Properties()), List.of())) {
            assertThatThrownBy(() -> managerSemProvider.getEntityManagerFactory("default"))
                    .isInstanceOf(JakartaBootException.class)
                    .hasMessageContaining("Nenhum PersistenceProvider");
        }
    }

    @Test
    void deveMapearTargetDatabaseEclipseLinkParaTodosOsBancos() {
        BootConfiguration emptyConfig = createConfig(new Properties());

        Map<String, String> expectedPlatforms = Map.of(
                "jdbc:h2:mem:db", "org.eclipse.persistence.platform.database.H2Platform",
                "jdbc:postgresql://localhost:5432/db", "org.eclipse.persistence.platform.database.PostgreSQLPlatform",
                "jdbc:mysql://localhost:3306/db", "org.eclipse.persistence.platform.database.MySQLPlatform",
                "jdbc:oracle:thin:@localhost:1521:xe", "org.eclipse.persistence.platform.database.OraclePlatform",
                "jdbc:sqlserver://localhost:1433;databaseName=db",
                "org.eclipse.persistence.platform.database.SQLServerPlatform");

        expectedPlatforms.forEach((url, expectedPlatform) -> {
            DataSourceConfig cfg = new DataSourceConfig(
                    "default", "java:app/jdbc/default", url,
                    "user", "pass", "Driver", "Dialect",
                    1, 5, 60_000L, 5_000L);
            Map<String, Object> mapped = JpaPropertiesMapper.mapJpaProperties(cfg, emptyConfig);
            assertThat(mapped).containsEntry("eclipselink.target-database", expectedPlatform);
        });
    }

}
