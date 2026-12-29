package io.github.jakartaboot.core.jpa;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.jdbc.DataSourceRegistry;
import io.github.jakartaboot.core.migration.DatabaseMigrationRunner;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.spi.PersistenceProvider;
import jakarta.persistence.spi.PersistenceProviderResolverHolder;
import jakarta.persistence.spi.PersistenceUnitInfo;

import javax.sql.DataSource;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PersistenceUnitManager implements AutoCloseable {

    public PersistenceUnitManager() {
        this.dsRegistry = null;
        this.bootConfig = null;
        this.migrationRunner = null;
        this.entityClassNames = List.of();
        this.emfFactory = null;
    }

    @FunctionalInterface
    public interface EmfFactoryFunction {
        EntityManagerFactory create(PersistenceUnitInfo info, Map<String, Object> properties);
    }

    private final DataSourceRegistry dsRegistry;
    private final BootConfiguration bootConfig;
    private final DatabaseMigrationRunner migrationRunner;
    private final List<String> entityClassNames;
    private final EmfFactoryFunction emfFactory;
    private final Map<String, EntityManagerFactory> factories = new ConcurrentHashMap<>();
    private volatile boolean migrationsExecuted = false;

    public PersistenceUnitManager(
            DataSourceRegistry dsRegistry,
            BootConfiguration bootConfig,
            List<String> entityClassNames) {
        this(dsRegistry, bootConfig, new DatabaseMigrationRunner(), entityClassNames,
                PersistenceUnitManager::createViaProvider);
    }

    public PersistenceUnitManager(
            DataSourceRegistry dsRegistry,
            BootConfiguration bootConfig,
            DatabaseMigrationRunner migrationRunner,
            List<String> entityClassNames,
            EmfFactoryFunction emfFactory) {
        this.dsRegistry = dsRegistry;
        this.bootConfig = bootConfig;
        this.migrationRunner = migrationRunner;
        this.entityClassNames = List.copyOf(entityClassNames);
        this.emfFactory = emfFactory;
    }

    public EntityManagerFactory getEntityManagerFactory(String unitName) {
        ensureMigrationsRan();
        return factories.computeIfAbsent(unitName, this::buildEmf);
    }

    private synchronized void ensureMigrationsRan() {
        if (!migrationsExecuted) {
            List<DataSourceConfig> configs = new ArrayList<>(dsRegistry.getAllConfigs());
            migrationRunner.runMigrations(configs, dsRegistry::getDataSource, bootConfig);
            migrationsExecuted = true;
        }
    }

    private EntityManagerFactory buildEmf(String unitName) {
        DataSourceConfig dsConfig = dsRegistry.getConfig(unitName)
                .orElseThrow(
                        () -> new JakartaBootException("Unidade de persistência desconhecida: '" + unitName + "'"));

        DataSource ds = dsRegistry.getDataSource(unitName);
        Map<String, Object> mappedProps = JpaPropertiesMapper.mapJpaProperties(dsConfig, bootConfig);

        Properties props = new Properties();
        props.putAll(mappedProps);

        boolean useJta = bootConfig.getBoolean("jakarta.jpa.jta.enabled", true);
        DynamicPersistenceUnitInfo puInfo = new DynamicPersistenceUnitInfo(
                unitName,
                ds,
                useJta,
                resolveManagedEntities(),
                props,
                Thread.currentThread().getContextClassLoader());

        return emfFactory.create(puInfo, mappedProps);
    }

    private static EntityManagerFactory createViaProvider(PersistenceUnitInfo info, Map<String, Object> properties) {
        List<PersistenceProvider> providers = PersistenceProviderResolverHolder
                .getPersistenceProviderResolver()
                .getPersistenceProviders();

        for (PersistenceProvider provider : providers) {
            EntityManagerFactory emf = provider.createContainerEntityManagerFactory(info, properties);
            if (emf != null) {
                return emf;
            }
        }
        throw new JakartaBootException(
                "Nenhum PersistenceProvider Jakarta Persistence 3.2 disponível para criar a unidade '"
                        + info.getPersistenceUnitName() + "'.");
    }

    private List<String> resolveManagedEntities() {
        if (!entityClassNames.isEmpty()) {
            return entityClassNames;
        }
        List<String> found = new ArrayList<>();
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        try {
            Enumeration<java.net.URL> roots = cl.getResources("");
            while (roots.hasMoreElements()) {
                java.net.URL url = roots.nextElement();
                String protocol = url.getProtocol();
                if ("file".equalsIgnoreCase(protocol)) {
                    java.nio.file.Path rootPath = java.nio.file.Paths.get(url.toURI());
                    try (var stream = java.nio.file.Files.walk(rootPath)) {
                        stream.filter(p -> p.toString().endsWith(".class"))
                                .forEach(p -> {
                                    String rel = rootPath.relativize(p).toString();
                                    String className = rel.substring(0, rel.length() - 6)
                                            .replace(java.io.File.separatorChar, '.');
                                    try {
                                        Class<?> clazz = Class.forName(className, false, cl);
                                        if (clazz.isAnnotationPresent(jakarta.persistence.Entity.class)) {
                                            found.add(className);
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                });
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return found;
    }

    @Override
    public void close() {
        factories.values().forEach(emf -> {
            if (emf.isOpen()) {
                emf.close();
            }
        });
        factories.clear();
    }
}
