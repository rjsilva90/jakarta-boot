package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;
import jakarta.faces.application.Application;
import jakarta.faces.event.AbortProcessingException;
import jakarta.faces.event.PostConstructApplicationEvent;
import jakarta.faces.event.SystemEvent;
import jakarta.faces.event.SystemEventListener;

/**
 * Registra {@link I18nElResolver} no {@link Application} do Jakarta Faces 4.1
 * apenas quando {@code jakarta.i18n.*} estiver configurado ou houver bundle {@code messages*.properties} (RF11).
 */
public class I18nFacesApplicationListener implements SystemEventListener {

    private final BootConfiguration config;

    public I18nFacesApplicationListener() {
        this(new BootConfiguration());
    }

    public I18nFacesApplicationListener(BootConfiguration config) {
        this.config = config;
    }

    @Override
    public boolean isListenerForSource(Object source) {
        return source instanceof Application;
    }

    @Override
    public void processEvent(SystemEvent event) throws AbortProcessingException {
        if (event instanceof PostConstructApplicationEvent postConstruct) {
            if (isI18nActive(config)) {
                Application app = postConstruct.getApplication();
                app.addELResolver(new I18nElResolver(new MessageBundleResolver(config)));
            }
        }
    }

    public static boolean isI18nActive(BootConfiguration config) {
        if (!config.getKeysWithPrefix("jakarta.i18n.").isEmpty()) {
            return true;
        }
        return new MessageBundleResolver(config).hasBundleAvailable();
    }
}
