package io.github.jakartaboot.core.cdi;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;
import io.github.jakartaboot.core.concurrency.VirtualThreadExecutorProvider;
import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.data.JakartaDataRepositoryMetadata;
import io.github.jakartaboot.core.health.HealthCheckEvaluator;
import io.github.jakartaboot.core.i18n.I18nMessageBundleBean;
import io.github.jakartaboot.core.i18n.MessageBundleResolver;
import io.github.jakartaboot.core.jdbc.DataSourceConfigParser;
import io.github.jakartaboot.core.jdbc.DataSourceRegistry;
import io.github.jakartaboot.core.jpa.PersistenceUnitManager;
import io.github.jakartaboot.core.runtime.RuntimeDetector;
import io.github.jakartaboot.core.runtime.ServerAdapterResolver;
import jakarta.data.repository.Repository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.build.compatible.spi.BuildCompatibleExtension;
import jakarta.enterprise.inject.build.compatible.spi.Discovery;
import jakarta.enterprise.inject.build.compatible.spi.Enhancement;
import jakarta.enterprise.inject.build.compatible.spi.MetaAnnotations;
import jakarta.enterprise.inject.build.compatible.spi.Parameters;
import jakarta.enterprise.inject.build.compatible.spi.ScannedClasses;
import jakarta.enterprise.inject.build.compatible.spi.Synthesis;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticBeanCreator;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticBeanDisposer;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticComponents;
import jakarta.enterprise.lang.model.AnnotationInfo;
import jakarta.enterprise.lang.model.declarations.ClassInfo;
import jakarta.enterprise.util.AnnotationLiteral;
import jakarta.inject.Named;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

import javax.sql.DataSource;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.stream.Stream;
import java.net.URL;
import java.nio.file.Path;

public class JakartaBootCdiExtension implements BuildCompatibleExtension {

    private final List<String> discoveredEntities = new ArrayList<>();
    private final List<JakartaDataRepositoryMetadata> discoveredRepositories = new ArrayList<>();
    private final List<String> discoveredSecuredClasses = new ArrayList<>();

    @Enhancement(types = Object.class, withAnnotations = Entity.class)
    public void discoverEntities(ClassInfo classInfo) {
        discoveredEntities.add(classInfo.name());
    }

    @Enhancement(types = Object.class, withAnnotations = {
            jakarta.annotation.security.RolesAllowed.class,
            jakarta.annotation.security.DeclareRoles.class
    })
    public void discoverSecuredTypes(jakarta.enterprise.inject.build.compatible.spi.ClassConfig classConfig) {
        discoveredSecuredClasses.add(classConfig.info().name());
    }

    @Discovery
    public void registerRepositoryStereotype(MetaAnnotations metaAnnotations) {
        metaAnnotations.addStereotype(Repository.class);
    }

    @Discovery
    public void scanWebappClasses(ScannedClasses scan) {
        if (new io.github.jakartaboot.core.runtime.RuntimeDetector()
                .detect() != io.github.jakartaboot.api.ServerType.TOMCAT) {
            return;
        }
        scanWebInfClassesIfPresent(scan);
    }

    private void scanWebInfClassesIfPresent(ScannedClasses scan) {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        if (cl == null) {
            return;
        }
        try {
            // Localiza a raiz de WEB-INF/classes (no Tomcat, o WebappClassLoader expõe URLs
            // file:/.../WEB-INF/classes/)
            Enumeration<URL> roots = cl.getResources("");
            while (roots.hasMoreElements()) {
                URL rootUrl = roots.nextElement();
                if ("file".equalsIgnoreCase(rootUrl.getProtocol())) {
                    Path rootPath = Paths.get(rootUrl.toURI());
                    String normalized = rootPath.toString().replace('\\', '/');
                    // Garante que estamos escaneando apenas o diretório de classes da aplicação
                    // (WEB-INF/classes ou target/classes)
                    if (normalized.endsWith("/WEB-INF/classes") || normalized.endsWith("/target/classes")) {
                        try (Stream<Path> walk = Files.walk(rootPath)) {
                            walk.filter(
                                    p -> p.toString().endsWith(".class") && !p.getFileName().toString().contains("$"))
                                    .forEach(classFile -> {
                                        String relative = rootPath.relativize(classFile).toString();
                                        String className = relative
                                                .substring(0, relative.length() - 6)
                                                .replace(File.separatorChar, '.');
                                        scan.add(className);
                                    });
                        }
                    }
                }
            }
        } catch (Exception e) {
            // Em servidores Full Profile (WildFly/Payara/Liberty), o container já escaneia
            // WEB-INF/classes nativamente
        }
    }

    @Enhancement(types = jakarta.data.repository.DataRepository.class, withSubtypes = true, withAnnotations = Repository.class)
    public void discoverRepositories(ClassInfo classInfo) {
        AnnotationInfo repoAnn = classInfo.annotation(Repository.class);
        String dataStore = "default";
        if (repoAnn != null && repoAnn.hasMember("dataStore")) {
            String configuredStore = repoAnn.member("dataStore").asString();
            if (configuredStore != null && !configuredStore.isBlank()) {
                dataStore = configuredStore;
            }
        }
        discoveredRepositories.add(new JakartaDataRepositoryMetadata(classInfo.name(), dataStore));
    }

    @Synthesis
    public void registerBeans(SyntheticComponents components) {
        BootConfiguration config = new BootConfiguration();
        ServerType serverType = new RuntimeDetector().detect();
        List<DataSourceConfig> dataSourceConfigs = DataSourceConfigParser.parseAll(config);

        components.addBean(BootConfiguration.class)
                .type(BootConfiguration.class)
                .scope(ApplicationScoped.class)
                .qualifier(Default.class)
                .createWith(BootConfigurationCreator.class);

        components.addBean(DataSourceRegistry.class)
                .type(DataSourceRegistry.class)
                .scope(ApplicationScoped.class)
                .qualifier(Default.class)
                .withParam("serverType", serverType.name())
                .createWith(DataSourceRegistryCreator.class);

        components.addBean(PersistenceUnitManager.class)
                .type(PersistenceUnitManager.class)
                .scope(ApplicationScoped.class)
                .qualifier(Default.class)
                .withParam("entities", discoveredEntities.toArray(String[]::new))
                .createWith(PersistenceUnitManagerCreator.class)
                .disposeWith(PersistenceUnitManagerDisposer.class);

        components.addBean(VirtualThreadExecutorProvider.class)
                .type(VirtualThreadExecutorProvider.class)
                .scope(ApplicationScoped.class)
                .qualifier(Default.class)
                .createWith(VirtualThreadExecutorCreator.class)
                .disposeWith(VirtualThreadExecutorDisposer.class);

        components.addBean(HealthCheckEvaluator.class)
                .type(HealthCheckEvaluator.class)
                .scope(ApplicationScoped.class)
                .qualifier(Default.class)
                .createWith(HealthCheckEvaluatorCreator.class);

        for (DataSourceConfig dsConfig : dataSourceConfigs) {
            var dsBuilder = components.addBean(DataSource.class)
                    .type(DataSource.class)
                    .scope(ApplicationScoped.class)
                    .withParam("dsName", dsConfig.name())
                    .createWith(DataSourceBeanCreator.class);

            var emfBuilder = components.addBean(EntityManagerFactory.class)
                    .type(EntityManagerFactory.class)
                    .scope(ApplicationScoped.class)
                    .withParam("unitName", dsConfig.name())
                    .createWith(EntityManagerFactoryCreator.class);

            var emBuilder = components.addBean(EntityManager.class)
                    .type(EntityManager.class)
                    .scope(RequestScoped.class)
                    .withParam("unitName", dsConfig.name())
                    .createWith(EntityManagerCreator.class)
                    .disposeWith(EntityManagerDisposer.class);

            var named = new NamedLiteral(dsConfig.name());
            dsBuilder.qualifier(named);
            emfBuilder.qualifier(named);
            emBuilder.qualifier(named);

            if (dsConfig.isDefault()) {
                dsBuilder.qualifier(Default.class);
                emfBuilder.qualifier(Default.class);
                emBuilder.qualifier(Default.class);
            }

        }

        // Registra cada interface @Repository (Jakarta Data 1.0) como bean CDI
        // injetável
        for (JakartaDataRepositoryMetadata repoMeta : discoveredRepositories) {
            try {
                Class<?> repoClass = Class.forName(
                        repoMeta.repositoryClassName(),
                        false,
                        Thread.currentThread().getContextClassLoader());
                registerRepositoryBean(components, repoClass, repoMeta);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(
                        "Falha ao carregar interface @Repository: " + repoMeta.repositoryClassName(), e);
            }
        }

        // Registra MessageBundleResolver (RF11)
        components.addBean(MessageBundleResolver.class)
                .type(MessageBundleResolver.class)
                .scope(ApplicationScoped.class)
                .qualifier(Default.class)
                .createWith(MessageBundleResolverCreator.class);


                // Registra bean EL #{msg} apenas se i18n estiver configurado ou houver bundle no classpath (RF11)
        if (isI18nActive(config)) {
            String bundleVar = config.getString("jakarta.i18n.bundle-var", MessageBundleResolver.DEFAULT_BUNDLE_VAR);
            components.addBean(I18nMessageBundleBean.class)
                    .type(I18nMessageBundleBean.class)
                    .type(java.util.Map.class)
                    .scope(RequestScoped.class)
                    .name(bundleVar)
                    .qualifier(Default.class)
                    .qualifier(new NamedLiteral(bundleVar))
                    .createWith(I18nMessageBundleBeanCreator.class);
        }

    }

    @jakarta.enterprise.inject.build.compatible.spi.Validation
    public void validateSecurityGuardrails() {
        BootConfiguration config = new BootConfiguration();
        io.github.jakartaboot.core.security.SecurityGuardrailsValidator.validate(
                config,
                discoveredSecuredClasses);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private <T> void registerRepositoryBean(
            SyntheticComponents components,
            Class<T> repoClass,
            JakartaDataRepositoryMetadata repoMeta) {
        Class<? extends SyntheticBeanCreator<T>> creatorClass = (Class) JakartaDataRepositoryCreator.class;

        components.addBean(repoClass)
                .type(repoClass)
                .scope(RequestScoped.class)
                .qualifier(Default.class)
                .withParam("repoClass", repoMeta.repositoryClassName())
                .withParam("unitName", repoMeta.resolvedUnitName())
                .createWith(creatorClass);
    }

    static boolean isI18nActive(BootConfiguration config) {
        if (!config.getKeysWithPrefix("jakarta.i18n.").isEmpty()) {
            return true;
        }
        return new MessageBundleResolver(config).hasBundleAvailable();
    }

    public static class I18nMessageBundleBeanCreator
            implements SyntheticBeanCreator<io.github.jakartaboot.core.i18n.I18nMessageBundleBean> {
        @Override
        public io.github.jakartaboot.core.i18n.I18nMessageBundleBean create(Instance<Object> lookup,
                Parameters params) {
            MessageBundleResolver resolver = lookup.select(MessageBundleResolver.class).get();
            return new io.github.jakartaboot.core.i18n.I18nMessageBundleBean(resolver);
        }
    }

    public List<JakartaDataRepositoryMetadata> getDiscoveredRepositories() {
        return List.copyOf(discoveredRepositories);
    }

    @SuppressWarnings("all")
    private static final class NamedLiteral extends AnnotationLiteral<Named> implements Named {
        private final String value;

        private NamedLiteral(String value) {
            this.value = value;
        }

        @Override
        public String value() {
            return value;
        }
    }

    public static class BootConfigurationCreator implements SyntheticBeanCreator<BootConfiguration> {
        @Override
        public BootConfiguration create(Instance<Object> lookup, Parameters params) {
            return new BootConfiguration();
        }
    }

    public static class DataSourceRegistryCreator implements SyntheticBeanCreator<DataSourceRegistry> {
        @Override
        public DataSourceRegistry create(Instance<Object> lookup, Parameters params) {
            BootConfiguration config = lookup.select(BootConfiguration.class).get();
            ServerType serverType = ServerType.valueOf(params.get("serverType", String.class));
            ServerAdapter adapter = new ServerAdapterResolver().resolve(serverType).orElse(null);
            return new DataSourceRegistry(DataSourceConfigParser.parseAll(config), adapter);
        }
    }

    public static class DataSourceBeanCreator implements SyntheticBeanCreator<DataSource> {
        @Override
        public DataSource create(Instance<Object> lookup, Parameters params) {
            String dsName = params.get("dsName", String.class);
            return lookup.select(DataSourceRegistry.class).get().getDataSource(dsName);
        }
    }

    public static class PersistenceUnitManagerCreator implements SyntheticBeanCreator<PersistenceUnitManager> {
        @Override
        public PersistenceUnitManager create(Instance<Object> lookup, Parameters params) {
            DataSourceRegistry registry = lookup.select(DataSourceRegistry.class).get();
            BootConfiguration config = lookup.select(BootConfiguration.class).get();
            String[] entities = params.get("entities", String[].class);
            return new PersistenceUnitManager(registry, config, List.of(entities != null ? entities : new String[0]));
        }
    }

    public static class PersistenceUnitManagerDisposer implements SyntheticBeanDisposer<PersistenceUnitManager> {
        @Override
        public void dispose(PersistenceUnitManager instance, Instance<Object> lookup, Parameters params) {
            instance.close();
        }
    }

    public static class EntityManagerFactoryCreator implements SyntheticBeanCreator<EntityManagerFactory> {
        @Override
        public EntityManagerFactory create(Instance<Object> lookup, Parameters params) {
            String unitName = params.get("unitName", String.class);
            return lookup.select(PersistenceUnitManager.class).get().getEntityManagerFactory(unitName);
        }
    }

    public static class EntityManagerCreator implements SyntheticBeanCreator<EntityManager> {
        @Override
        public EntityManager create(Instance<Object> lookup, Parameters params) {
            String unitName = params.get("unitName", String.class);
            return lookup.select(PersistenceUnitManager.class).get()
                    .getEntityManagerFactory(unitName)
                    .createEntityManager();
        }
    }

    public static class EntityManagerDisposer implements SyntheticBeanDisposer<EntityManager> {
        @Override
        public void dispose(EntityManager em, Instance<Object> lookup, Parameters params) {
            if (em.isOpen()) {
                em.close();
            }
        }
    }

    public static class VirtualThreadExecutorCreator implements SyntheticBeanCreator<VirtualThreadExecutorProvider> {
        @Override
        public VirtualThreadExecutorProvider create(Instance<Object> lookup, Parameters params) {
            return new VirtualThreadExecutorProvider(lookup.select(BootConfiguration.class).get());
        }
    }

    public static class VirtualThreadExecutorDisposer implements SyntheticBeanDisposer<VirtualThreadExecutorProvider> {
        @Override
        public void dispose(VirtualThreadExecutorProvider instance, Instance<Object> lookup, Parameters params) {
            instance.close();
        }
    }

    public static class HealthCheckEvaluatorCreator implements SyntheticBeanCreator<HealthCheckEvaluator> {
        @Override
        public HealthCheckEvaluator create(Instance<Object> lookup, Parameters params) {
            return new HealthCheckEvaluator(lookup.select(DataSourceRegistry.class).get());
        }
    }

    public static class JakartaDataRepositoryCreator implements SyntheticBeanCreator<Object> {
        @Override
        public Object create(Instance<Object> lookup, Parameters params) {
            String repoClassName = params.get("repoClass", String.class);
            String unitName = params.get("unitName", String.class);

            EntityManager em = lookup.select(EntityManager.class, new NamedLiteral(unitName)).get();

            try {
                Class<?> repoInterface = Class.forName(repoClassName, true,
                        Thread.currentThread().getContextClassLoader());
                return io.github.jakartaboot.core.data.JakartaDataRepositoryProxyFactory.createProxy(repoInterface, em);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("Interface @Repository não encontrada: " + repoClassName, e);
            }
        }
    }

    @jakarta.enterprise.inject.build.compatible.spi.Synthesis
    public void registerTomcatJtaBeans(jakarta.enterprise.inject.build.compatible.spi.SyntheticComponents syn) {
        if (new io.github.jakartaboot.core.runtime.RuntimeDetector()
                .detect() != io.github.jakartaboot.api.ServerType.TOMCAT) {
            return;
        }
        try {
            ClassLoader cl = Thread.currentThread().getContextClassLoader();
            Class.forName("com.arjuna.ats.jta.TransactionManager", false, cl);

            syn.addBean(jakarta.transaction.TransactionManager.class)
                    .type(jakarta.transaction.TransactionManager.class)
                    .scope(jakarta.enterprise.context.ApplicationScoped.class)
                    .alternative(true)
                    .priority(jakarta.interceptor.Interceptor.Priority.APPLICATION + 100)
                    .createWith(TomcatTransactionManagerCreator.class);

            syn.addBean(jakarta.transaction.TransactionSynchronizationRegistry.class)
                    .type(jakarta.transaction.TransactionSynchronizationRegistry.class)
                    .scope(jakarta.enterprise.context.ApplicationScoped.class)
                    .alternative(true)
                    .priority(jakarta.interceptor.Interceptor.Priority.APPLICATION + 100)
                    .createWith(TomcatTransactionSyncRegistryCreator.class);
        } catch (ClassNotFoundException ignored) {
            // Narayana não está no classpath
        }
    }

    public static class TomcatTransactionManagerCreator
            implements
            jakarta.enterprise.inject.build.compatible.spi.SyntheticBeanCreator<jakarta.transaction.TransactionManager> {
        @Override
        public jakarta.transaction.TransactionManager create(
                jakarta.enterprise.inject.Instance<Object> lookup,
                jakarta.enterprise.inject.build.compatible.spi.Parameters params) {
            try {
                ClassLoader cl = Thread.currentThread().getContextClassLoader();
                Class<?> tmClass = Class.forName("com.arjuna.ats.jta.TransactionManager", true, cl);
                return (jakarta.transaction.TransactionManager) tmClass.getMethod("transactionManager").invoke(null);
            } catch (Exception e) {
                throw new IllegalStateException("Falha ao criar TransactionManager do Narayana", e);
            }
        }
    }

    public static class TomcatTransactionSyncRegistryCreator
            implements
            jakarta.enterprise.inject.build.compatible.spi.SyntheticBeanCreator<jakarta.transaction.TransactionSynchronizationRegistry> {
        @Override
        public jakarta.transaction.TransactionSynchronizationRegistry create(
                jakarta.enterprise.inject.Instance<Object> lookup,
                jakarta.enterprise.inject.build.compatible.spi.Parameters params) {
            try {
                ClassLoader cl = Thread.currentThread().getContextClassLoader();
                Class<?> tsrClass = Class.forName(
                        "com.arjuna.ats.internal.jta.transaction.arjunacore.TransactionSynchronizationRegistryImple",
                        true, cl);
                return (jakarta.transaction.TransactionSynchronizationRegistry) tsrClass.getDeclaredConstructor()
                        .newInstance();
            } catch (Exception e) {
                throw new IllegalStateException("Falha ao criar TransactionSynchronizationRegistry do Narayana", e);
            }
        }
    }

}
