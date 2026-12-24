package io.github.jakartaboot.core.migration;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;

import javax.sql.DataSource;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

public final class DatabaseMigrationRunner {

    @FunctionalInterface
    public interface MigrationExecutor {
        void migrate(DataSourceConfig config, DataSource dataSource, BootConfiguration bootConfig) throws Exception;
    }

    private final Predicate<String> classPresenceChecker;
    private final MigrationExecutor flywayExecutor;
    private final MigrationExecutor liquibaseExecutor;

    public DatabaseMigrationRunner() {
        this(
                DatabaseMigrationRunner::isClassPresent,
                DatabaseMigrationRunner::executeFlywayReflectively,
                DatabaseMigrationRunner::executeLiquibaseReflectively
        );
    }

    // Construtor para testes unitários isolados
    public DatabaseMigrationRunner(
            Predicate<String> classPresenceChecker,
            MigrationExecutor flywayExecutor,
            MigrationExecutor liquibaseExecutor
    ) {
        this.classPresenceChecker = classPresenceChecker;
        this.flywayExecutor = flywayExecutor;
        this.liquibaseExecutor = liquibaseExecutor;
    }

    public void runMigrations(List<DataSourceConfig> configs, Function<String, DataSource> dsResolver, BootConfiguration bootConfig) {
        if (configs.isEmpty()) {
            return;
        }

        boolean flywayDetected = classPresenceChecker.test("org.flywaydb.core.Flyway");
        boolean liquibaseDetected = classPresenceChecker.test("liquibase.Liquibase");

        boolean flywayEnabled = bootConfig.getBoolean("jakarta.flyway.enabled", flywayDetected);
        boolean liquibaseEnabled = bootConfig.getBoolean("jakarta.liquibase.enabled", liquibaseDetected);

        if (!flywayEnabled && !liquibaseEnabled) {
            return;
        }

        for (DataSourceConfig cfg : configs) {
            DataSource ds = dsResolver.apply(cfg.name());
            try {
                if (flywayEnabled && flywayDetected) {
                    flywayExecutor.migrate(cfg, ds, bootConfig);
                }
                if (liquibaseEnabled && liquibaseDetected) {
                    liquibaseExecutor.migrate(cfg, ds, bootConfig);
                }
            } catch (Exception e) {
                throw new JakartaBootException(
                        "Falha ao executar migrations de banco de dados para o DataSource '" + cfg.name() + "': " + e.getMessage(), e
                );
            }
        }
    }

    private static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, Thread.currentThread().getContextClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static void executeFlywayReflectively(DataSourceConfig cfg, DataSource ds, BootConfiguration bootConfig) throws Exception {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        Class<?> flywayClass = Class.forName("org.flywaydb.core.Flyway", true, cl);
        Object configBuilder = flywayClass.getMethod("configure", ClassLoader.class).invoke(null, cl);

        Method dataSourceMethod = configBuilder.getClass().getMethod("dataSource", DataSource.class);
        dataSourceMethod.invoke(configBuilder, ds);

        String location = bootConfig.getString("jakarta.flyway.locations", "classpath:db/migration");
        Method locationsMethod = configBuilder.getClass().getMethod("locations", String[].class);
        locationsMethod.invoke(configBuilder, (Object) new String[]{location});

        Object flywayInstance = configBuilder.getClass().getMethod("load").invoke(configBuilder);
        flywayClass.getMethod("migrate").invoke(flywayInstance);
    }

    private static void executeLiquibaseReflectively(DataSourceConfig cfg, DataSource ds, BootConfiguration bootConfig) throws Exception {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        Class<?> dbFactoryClass = Class.forName("liquibase.database.DatabaseFactory", true, cl);
        Class<?> jdbcConnClass = Class.forName("liquibase.database.jvm.JdbcConnection", true, cl);
        Class<?> resourceAccessorClass = Class.forName("liquibase.resource.ClassLoaderResourceAccessor", true, cl);
        Class<?> liquibaseClass = Class.forName("liquibase.Liquibase", true, cl);

        String changeLog = bootConfig.getString("jakarta.liquibase.change-log", "db/changelog/db.changelog-master.yaml");

        try (Connection conn = ds.getConnection()) {
            Object jdbcConn = jdbcConnClass.getConstructor(Connection.class).newInstance(conn);
            Object factory = dbFactoryClass.getMethod("getInstance").invoke(null);
            Class<?> dbConnectionInterface = Class.forName("liquibase.database.DatabaseConnection", true, cl);
            Object database = dbFactoryClass.getMethod("findCorrectDatabaseImplementation", dbConnectionInterface)
                    .invoke(factory, jdbcConn);

            Object accessor = resourceAccessorClass.getConstructor(ClassLoader.class).newInstance(cl);
            Class<?> resAccessorInterface = Class.forName("liquibase.resource.ResourceAccessor", true, cl);
            Class<?> databaseInterface = Class.forName("liquibase.database.Database", true, cl);

            Object liquibase = liquibaseClass
                    .getConstructor(String.class, resAccessorInterface, databaseInterface)
                    .newInstance(changeLog, accessor, database);

            liquibaseClass.getMethod("update", String.class).invoke(liquibase, "");
        }
    }
}
