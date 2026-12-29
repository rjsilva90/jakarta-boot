package io.github.jakartaboot.core.cdi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;

import java.lang.annotation.Annotation;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.i18n.I18nMessageBundleBean;
import io.github.jakartaboot.core.i18n.MessageBundleResolver;
import io.github.jakartaboot.core.jdbc.DataSourceRegistry;
import io.github.jakartaboot.core.jpa.PersistenceUnitManager;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.build.compatible.spi.Parameters;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticBeanBuilder;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticComponents;
import jakarta.inject.Named;

class JakartaBootCdiExtensionTest {

    @Test
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void deveRegistrarBeansSinteticosDeConfiguracaoRegistryEDataSources() {
        System.setProperty("jakarta.datasource.url", "jdbc:h2:mem:defaultdb");
        System.setProperty("jakarta.datasource.auditoria.url", "jdbc:h2:mem:auditdb");

        try {
            SyntheticComponents components = mock(SyntheticComponents.class);
            SyntheticBeanBuilder beanBuilder = mock(SyntheticBeanBuilder.class, RETURNS_SELF);
            when(components.addBean(any())).thenReturn(beanBuilder);

            JakartaBootCdiExtension extension = new JakartaBootCdiExtension();
            extension.registerBeans(components);

            // Verifica registro de BootConfiguration, DataSourceRegistry e 2 DataSources
            verify(components).addBean(BootConfiguration.class);
            verify(components).addBean(DataSourceRegistry.class);
            verify(components, times(2)).addBean(DataSource.class);

            // Verifica qualificador @Default e @Named("auditoria") (DataSource,
            // EntityManagerFactory e EntityManager)
            verify(beanBuilder, atLeast(6)).qualifier(Default.class);
            verify(beanBuilder, times(3)).qualifier(
                    argThat((Annotation ann) -> ann instanceof Named named && "auditoria".equals(named.value())));
        } finally {
            System.clearProperty("jakarta.datasource.url");
            System.clearProperty("jakarta.datasource.auditoria.url");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void deveExecutarSyntheticBeanCreatorsCorretamente() {
        System.setProperty("jakarta.datasource.url", "jdbc:h2:mem:testdb");

        try {
            // 1. Testa BootConfigurationCreator
            var configCreator = new JakartaBootCdiExtension.BootConfigurationCreator();
            BootConfiguration config = configCreator.create(mock(Instance.class), mock(Parameters.class));
            assertThat(config.getString("jakarta.datasource.url")).contains("jdbc:h2:mem:testdb");

            // 2. Testa DataSourceRegistryCreator
            Instance<Object> lookup = mock(Instance.class);
            Instance<BootConfiguration> configInstance = mock(Instance.class);
            when(configInstance.get()).thenReturn(config);
            when(lookup.select(BootConfiguration.class)).thenReturn(configInstance);

            Parameters registryParams = mock(Parameters.class);
            when(registryParams.get("serverType", String.class)).thenReturn("WILDFLY");

            var registryCreator = new JakartaBootCdiExtension.DataSourceRegistryCreator();
            DataSourceRegistry registry = registryCreator.create(lookup, registryParams);
            assertThat(registry.getConfig("default")).isPresent();

            // 3. Testa DataSourceBeanCreator
            DataSource mockDs = mock(DataSource.class);
            DataSourceRegistry mockRegistry = mock(DataSourceRegistry.class);
            when(mockRegistry.getDataSource("default")).thenReturn(mockDs);

            Instance<DataSourceRegistry> registryInstance = mock(Instance.class);
            when(registryInstance.get()).thenReturn(mockRegistry);
            when(lookup.select(DataSourceRegistry.class)).thenReturn(registryInstance);

            Parameters dsParams = mock(Parameters.class);
            when(dsParams.get("dsName", String.class)).thenReturn("default");

            var dsCreator = new JakartaBootCdiExtension.DataSourceBeanCreator();
            assertThat(dsCreator.create(lookup, dsParams)).isSameAs(mockDs);
        } finally {
            System.clearProperty("jakarta.datasource.url");
        }
    }

    @Test
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void deveDescobrirERegistrarEntitiesERepositoriesJakartaData() {
        JakartaBootCdiExtension extension = new JakartaBootCdiExtension();

        jakarta.enterprise.lang.model.declarations.ClassInfo entityClass = mock(
                jakarta.enterprise.lang.model.declarations.ClassInfo.class);
        when(entityClass.name()).thenReturn("com.exemplo.Pedido");
        extension.discoverEntities(entityClass);

        jakarta.enterprise.lang.model.declarations.ClassInfo repoClass = mock(
                jakarta.enterprise.lang.model.declarations.ClassInfo.class);

        jakarta.enterprise.lang.model.AnnotationMember storeMember = (jakarta.enterprise.lang.model.AnnotationMember) java.lang.reflect.Proxy
                .newProxyInstance(
                        getClass().getClassLoader(),
                        new Class<?>[] { jakarta.enterprise.lang.model.AnnotationMember.class },
                        (proxy, method, args) -> "asString".equals(method.getName()) ? "auditoria" : null);

        jakarta.enterprise.lang.model.AnnotationInfo repoAnn = (jakarta.enterprise.lang.model.AnnotationInfo) java.lang.reflect.Proxy
                .newProxyInstance(
                        getClass().getClassLoader(),
                        new Class<?>[] { jakarta.enterprise.lang.model.AnnotationInfo.class },
                        (proxy, method, args) -> switch (method.getName()) {
                            case "hasMember" -> "dataStore".equals(args[0]);
                            case "member" -> "dataStore".equals(args[0]) ? storeMember : null;
                            default -> null;
                        });

        String realRepoName = "io.github.jakartaboot.core.data.JakartaDataRepositoryProxyTest$ItemTesteRepository";
        when(repoClass.name()).thenReturn(realRepoName);
        when(repoClass.annotation(jakarta.data.repository.Repository.class)).thenReturn(repoAnn);

        extension.discoverRepositories(repoClass);

        assertThat(extension.getDiscoveredRepositories())
                .hasSize(1)
                .first()
                .extracting(r -> r.resolvedUnitName())
                .isEqualTo("auditoria");

        // Executa registerBeans com o repositório descoberto para cobrir
        // registerRepositoryBean
        SyntheticComponents components = mock(SyntheticComponents.class);
        SyntheticBeanBuilder beanBuilder = mock(SyntheticBeanBuilder.class, RETURNS_SELF);
        when(components.addBean(any())).thenReturn(beanBuilder);

        extension.registerBeans(components);
        verify(components, atLeastOnce()).addBean(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void deveExecutarCreatorsEDisposersDePersistencia() {
        Instance<Object> lookup = mock(Instance.class);
        Parameters params = mock(Parameters.class);

        DataSourceRegistry mockRegistry = mock(DataSourceRegistry.class);
        BootConfiguration mockConfig = mock(BootConfiguration.class);
        PersistenceUnitManager mockPuManager = mock(PersistenceUnitManager.class);
        jakarta.persistence.EntityManagerFactory mockEmf = mock(jakarta.persistence.EntityManagerFactory.class);
        jakarta.persistence.EntityManager mockEm = mock(jakarta.persistence.EntityManager.class);

        Instance<DataSourceRegistry> regInst = mock(Instance.class);
        when(regInst.get()).thenReturn(mockRegistry);
        when(lookup.select(DataSourceRegistry.class)).thenReturn(regInst);

        Instance<BootConfiguration> cfgInst = mock(Instance.class);
        when(cfgInst.get()).thenReturn(mockConfig);
        when(lookup.select(BootConfiguration.class)).thenReturn(cfgInst);

        Instance<PersistenceUnitManager> puInst = mock(Instance.class);
        when(puInst.get()).thenReturn(mockPuManager);
        when(lookup.select(PersistenceUnitManager.class)).thenReturn(puInst);

        when(params.get("entities", String[].class)).thenReturn(new String[] { "com.exemplo.Cliente" });
        when(params.get("unitName", String.class)).thenReturn("default");
        when(mockPuManager.getEntityManagerFactory("default")).thenReturn(mockEmf);
        when(mockEmf.createEntityManager()).thenReturn(mockEm);
        when(mockEm.isOpen()).thenReturn(true);

        // 1. PersistenceUnitManagerCreator & Disposer
        var puCreator = new JakartaBootCdiExtension.PersistenceUnitManagerCreator();
        PersistenceUnitManager createdPu = puCreator.create(lookup, params);
        assertThat(createdPu).isNotNull();

        var puDisposer = new JakartaBootCdiExtension.PersistenceUnitManagerDisposer();
        puDisposer.dispose(mockPuManager, lookup, params);
        verify(mockPuManager).close();

        // 2. EntityManagerFactoryCreator
        var emfCreator = new JakartaBootCdiExtension.EntityManagerFactoryCreator();
        assertThat(emfCreator.create(lookup, params)).isSameAs(mockEmf);

        // 3. EntityManagerCreator & Disposer
        var emCreator = new JakartaBootCdiExtension.EntityManagerCreator();
        assertThat(emCreator.create(lookup, params)).isSameAs(mockEm);

        var emDisposer = new JakartaBootCdiExtension.EntityManagerDisposer();
        emDisposer.dispose(mockEm, lookup, params);
        verify(mockEm).close();
    }

    @Test
    @SuppressWarnings("unchecked")
    void deveExecutarJakartaDataRepositoryCreator() {
        Instance<Object> lookup = mock(Instance.class);
        Parameters params = mock(Parameters.class);
        jakarta.persistence.EntityManager mockEm = mock(jakarta.persistence.EntityManager.class);

        Instance<jakarta.persistence.EntityManager> emInst = mock(Instance.class);
        when(emInst.get()).thenReturn(mockEm);
        when(lookup.select(eq(jakarta.persistence.EntityManager.class), any(java.lang.annotation.Annotation[].class)))
                .thenReturn(emInst);

        when(params.get("repoClass", String.class))
                .thenReturn("io.github.jakartaboot.core.data.JakartaDataRepositoryProxyTest$ItemTesteRepository");
        when(params.get("unitName", String.class)).thenReturn("default");

        var creator = new JakartaBootCdiExtension.JakartaDataRepositoryCreator();
        Object proxy = creator.create(lookup, params);
        assertThat(proxy).isNotNull();
        assertThat(proxy.toString()).contains("JakartaBootRepositoryProxy");
    }

    @Test
    @SuppressWarnings("unchecked")
    void deveExecutarCreatorsDeInfraestruturaI18nVirtualThreadsEHealth() {
        Instance<Object> lookup = mock(Instance.class);
        Parameters params = mock(Parameters.class);

        BootConfiguration mockConfig = new BootConfiguration();
        DataSourceRegistry mockRegistry = mock(DataSourceRegistry.class);

        Instance<BootConfiguration> cfgInst = mock(Instance.class);
        when(cfgInst.get()).thenReturn(mockConfig);
        when(lookup.select(BootConfiguration.class)).thenReturn(cfgInst);

        Instance<DataSourceRegistry> regInst = mock(Instance.class);
        when(regInst.get()).thenReturn(mockRegistry);
        when(lookup.select(DataSourceRegistry.class)).thenReturn(regInst);

        // 1. MessageBundleResolverCreator
        var bundleCreator = new MessageBundleResolverCreator();
        assertThat(bundleCreator.create(lookup, params)).isNotNull();

        // 2. VirtualThreadExecutorCreator & Disposer
        var vtCreator = new JakartaBootCdiExtension.VirtualThreadExecutorCreator();
        var vtProvider = vtCreator.create(lookup, params);
        assertThat(vtProvider).isNotNull();
        new JakartaBootCdiExtension.VirtualThreadExecutorDisposer().dispose(vtProvider, lookup, params);

        // 3. HealthCheckEvaluatorCreator
        var healthCreator = new JakartaBootCdiExtension.HealthCheckEvaluatorCreator();
        assertThat(healthCreator.create(lookup, params)).isNotNull();

        // 4. Validação de Guardrails e MetaAnnotations
        JakartaBootCdiExtension extension = new JakartaBootCdiExtension();
        extension.validateSecurityGuardrails();

        var metaAnnotations = mock(jakarta.enterprise.inject.build.compatible.spi.MetaAnnotations.class);
        extension.registerRepositoryStereotype(metaAnnotations);
        verify(metaAnnotations).addStereotype(jakarta.data.repository.Repository.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void deveExecutarCreatorsDeI18nVirtualThreadsEHealthCheck() {
        Instance<Object> lookup = mock(Instance.class);
        Parameters params = mock(Parameters.class);

        BootConfiguration mockConfig = new BootConfiguration();
        MessageBundleResolver realResolver = new MessageBundleResolver(mockConfig);
        DataSourceRegistry mockRegistry = mock(DataSourceRegistry.class);

        Instance<BootConfiguration> cfgInst = mock(Instance.class);
        when(cfgInst.get()).thenReturn(mockConfig);
        when(lookup.select(BootConfiguration.class)).thenReturn(cfgInst);

        Instance<MessageBundleResolver> resolverInst = mock(Instance.class);
        when(resolverInst.get()).thenReturn(realResolver);
        when(lookup.select(MessageBundleResolver.class)).thenReturn(resolverInst);

        Instance<DataSourceRegistry> regInst = mock(Instance.class);
        when(regInst.get()).thenReturn(mockRegistry);
        when(lookup.select(DataSourceRegistry.class)).thenReturn(regInst);

        // 1. MessageBundleResolverCreator
        MessageBundleResolver createdResolver = new MessageBundleResolverCreator().create(lookup, params);
        assertThat(createdResolver).isNotNull();

        // 3. VirtualThreadExecutorCreator & Disposer
        var vtProvider = new JakartaBootCdiExtension.VirtualThreadExecutorCreator().create(lookup, params);
        assertThat(vtProvider).isNotNull();
        new JakartaBootCdiExtension.VirtualThreadExecutorDisposer().dispose(vtProvider, lookup, params);

        // 4. HealthCheckEvaluatorCreator
        assertThat(new JakartaBootCdiExtension.HealthCheckEvaluatorCreator().create(lookup, params)).isNotNull();
    }

    @Test
    void deveEscanearClassesDaAplicacaoNoDiscovery(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir)
            throws Exception {
        JakartaBootCdiExtension extension = new JakartaBootCdiExtension();
        var scannedClasses = mock(jakarta.enterprise.inject.build.compatible.spi.ScannedClasses.class);

        // 1. Fora do Tomcat (ex: GlassFish/WildFly/Payara): não escaneia manualmente
        extension.scanWebappClasses(scannedClasses);
        verifyNoInteractions(scannedClasses);

        // 2. Cria uma estrutura falsa WEB-INF/classes/com/exemplo/DummyBean.class
        java.nio.file.Path webInfClasses = tempDir.resolve("WEB-INF/classes");
        java.nio.file.Path dummyClass = webInfClasses.resolve("com/exemplo/DummyBean.class");
        java.nio.file.Files.createDirectories(dummyClass.getParent());
        java.nio.file.Files.write(dummyClass, new byte[] { 0 });

        String prevCatalinaHome = System.getProperty("catalina.home");
        ClassLoader prevCl = Thread.currentThread().getContextClassLoader();
        System.setProperty("catalina.home", "/tmp/tomcat-test");
        try (var urlCl = new java.net.URLClassLoader(new java.net.URL[] { webInfClasses.toUri().toURL() }, prevCl)) {
            Thread.currentThread().setContextClassLoader(urlCl);
            extension.scanWebappClasses(scannedClasses);
            verify(scannedClasses).add("com.exemplo.DummyBean");
        } finally {
            Thread.currentThread().setContextClassLoader(prevCl);
            if (prevCatalinaHome != null) {
                System.setProperty("catalina.home", prevCatalinaHome);
            } else {
                System.clearProperty("catalina.home");
            }
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void deveRegistrarECriarBeansJtaDoNarayanaNoTomcat() {
        JakartaBootCdiExtension extension = new JakartaBootCdiExtension();
        var syn = mock(jakarta.enterprise.inject.build.compatible.spi.SyntheticComponents.class);
        var builder = mock(jakarta.enterprise.inject.build.compatible.spi.SyntheticBeanBuilder.class, RETURNS_SELF);
        when(syn.addBean(any())).thenReturn(builder);

        String prevCatalinaHome = System.getProperty("catalina.home");
        System.setProperty("catalina.home", "/tmp/tomcat-test");
        try {
            extension.registerTomcatJtaBeans(syn);

            verify(syn).addBean(jakarta.transaction.TransactionManager.class);
            verify(syn).addBean(jakarta.transaction.TransactionSynchronizationRegistry.class);

            var tm = new JakartaBootCdiExtension.TomcatTransactionManagerCreator().create(null, null);
            var tsr = new JakartaBootCdiExtension.TomcatTransactionSyncRegistryCreator().create(null, null);

            org.assertj.core.api.Assertions.assertThat(tm).isNotNull();
            org.assertj.core.api.Assertions.assertThat(tsr).isNotNull();
        } finally {
            if (prevCatalinaHome != null) {
                System.setProperty("catalina.home", prevCatalinaHome);
            } else {
                System.clearProperty("catalina.home");
            }
        }
    }

    @Test
    void deveCobrirCenariosDeExcecaoEOutrosServidoresNoJtaTomcat() {
        JakartaBootCdiExtension extension = new JakartaBootCdiExtension();
        var syn = mock(jakarta.enterprise.inject.build.compatible.spi.SyntheticComponents.class);

        // 1. Cobre retorno antecipado quando não é Tomcat
        extension.registerTomcatJtaBeans(syn);
        verifyNoInteractions(syn);

        String prevCatalinaHome = System.getProperty("catalina.home");
        ClassLoader prevCl = Thread.currentThread().getContextClassLoader();
        System.setProperty("catalina.home", "/tmp/tomcat-test");
        try {
            // 2. Simula ClassLoader sem Narayana para cobrir ClassNotFoundException e catch
            // nos Creators
            ClassLoader withoutNarayanaCl = new ClassLoader(prevCl) {
                @Override
                public Class<?> loadClass(String name) throws ClassNotFoundException {
                    if (name.startsWith("com.arjuna.")) {
                        throw new ClassNotFoundException(name);
                    }
                    return super.loadClass(name);
                }
            };
            Thread.currentThread().setContextClassLoader(withoutNarayanaCl);

            extension.registerTomcatJtaBeans(syn);
            verifyNoInteractions(syn);

            org.assertj.core.api.Assertions.assertThatThrownBy(
                    () -> new JakartaBootCdiExtension.TomcatTransactionManagerCreator().create(null, null))
                    .isInstanceOf(IllegalStateException.class);

            org.assertj.core.api.Assertions.assertThatThrownBy(
                    () -> new JakartaBootCdiExtension.TomcatTransactionSyncRegistryCreator().create(null, null))
                    .isInstanceOf(IllegalStateException.class);
        } finally {
            Thread.currentThread().setContextClassLoader(prevCl);
            if (prevCatalinaHome != null) {
                System.setProperty("catalina.home", prevCatalinaHome);
            } else {
                System.clearProperty("catalina.home");
            }
        }
    }

        @Test
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void deveRegistrarBeanDeMensagensApenasQuandoI18nEstiverAtivo() {
        // 1. Sem configuração jakarta.i18n.* e sem messages.properties no classpath -> NÃO registra bean EL
        SyntheticComponents componentsSemI18n = mock(SyntheticComponents.class);
        SyntheticBeanBuilder builderSemI18n = mock(SyntheticBeanBuilder.class, RETURNS_SELF);
        when(componentsSemI18n.addBean(any())).thenReturn(builderSemI18n);

        JakartaBootCdiExtension extension = new JakartaBootCdiExtension();
        extension.registerBeans(componentsSemI18n);

        verify(componentsSemI18n, never()).addBean(I18nMessageBundleBean.class);

        // 2. Com propriedade jakarta.i18n.* configurada -> registra I18nMessageBundleBean com @Named("msg") e executa Creator
        System.setProperty("jakarta.i18n.default-locale", "pt-BR");
        try {
            SyntheticComponents componentsComI18n = mock(SyntheticComponents.class);
            SyntheticBeanBuilder builderComI18n = mock(SyntheticBeanBuilder.class, RETURNS_SELF);
            when(componentsComI18n.addBean(any())).thenReturn(builderComI18n);

            extension.registerBeans(componentsComI18n);

            // ---> POSIÇÃO EXATA:
            verify(componentsComI18n).addBean(I18nMessageBundleBean.class);
            verify(builderComI18n).name("msg");
            verify(builderComI18n).qualifier(
                    argThat((Annotation ann) -> ann instanceof Named named && "msg".equals(named.value())));

            Instance<Object> lookup = mock(Instance.class);
            Parameters params = mock(Parameters.class);
            MessageBundleResolver resolver = new MessageBundleResolver(new BootConfiguration());
            Instance<MessageBundleResolver> resolverInst = mock(Instance.class);
            when(resolverInst.get()).thenReturn(resolver);
            when(lookup.select(MessageBundleResolver.class)).thenReturn(resolverInst);

            I18nMessageBundleBean bean = new JakartaBootCdiExtension.I18nMessageBundleBeanCreator()
                    .create(lookup, params);
            assertThat(bean).isNotNull();
            assertThat(bean.get("chave.teste")).isEqualTo("???chave.teste???");
        } finally {
            System.clearProperty("jakarta.i18n.default-locale");
        }
    }

}
