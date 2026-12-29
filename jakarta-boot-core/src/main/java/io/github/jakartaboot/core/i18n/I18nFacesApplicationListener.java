package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;
import jakarta.faces.FactoryFinder;
import jakarta.faces.application.Application;
import jakarta.faces.application.ApplicationFactory;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;

import java.util.function.Supplier;

/**
 * Registra {@link I18nElResolver} no {@link Application} do Jakarta Faces 4.1
 * durante o ciclo de vida do {@link ServletContextListener}, ativado apenas quando
 * {@code jakarta.i18n.*} estiver configurado ou houver bundle {@code messages*.properties} (RF11).
 */
public class I18nFacesApplicationListener implements ServletContextListener {

    private final BootConfiguration config;
    private final Supplier<Application> applicationSupplier;

    public I18nFacesApplicationListener() {
        this(new BootConfiguration());
    }

    public I18nFacesApplicationListener(BootConfiguration config) {
        this(config, I18nFacesApplicationListener::resolveFacesApplication);
    }

    I18nFacesApplicationListener(BootConfiguration config, Supplier<Application> applicationSupplier) {
        this.config = config;
        this.applicationSupplier = applicationSupplier;
    }

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        if (!isI18nActive(config)) {
            return;
        }
        try {
            Application app = applicationSupplier.get();
            if (app != null) {
                app.addELResolver(new I18nElResolver(new MessageBundleResolver(config)));
            }
        } catch (Throwable ignored) {
            // Caso o ApplicationFactory ainda não esteja disponível neste ponto, o bean CDI @Named(bundleVar) assume
        }
    }

    private static Application resolveFacesApplication() {
        ApplicationFactory appFactory =
                (ApplicationFactory) FactoryFinder.getFactory(FactoryFinder.APPLICATION_FACTORY);
        return appFactory != null ? appFactory.getApplication() : null;
    }

    public static boolean isI18nActive(BootConfiguration config) {
        if (!config.getKeysWithPrefix("jakarta.i18n.").isEmpty()) {
            return true;
        }
        return new MessageBundleResolver(config).hasBundleAvailable();
    }
}
