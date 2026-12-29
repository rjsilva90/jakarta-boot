package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import jakarta.faces.application.Application;
import jakarta.servlet.ServletContextEvent;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class I18nFacesApplicationListenerTest {

    @Test
    void shouldRegisterElResolverOnlyWhenI18nIsConfigured() {
        Application app = mock(Application.class);
        ServletContextEvent event = mock(ServletContextEvent.class);

        // 1. Sem configuração jakarta.i18n.* -> não adiciona ELResolver
        BootConfiguration emptyConfig = BootConfigurationTestHelper.fromProperties(new Properties());
        I18nFacesApplicationListener inactiveListener = new I18nFacesApplicationListener(emptyConfig, () -> app);
        assertThat(I18nFacesApplicationListener.isI18nActive(emptyConfig)).isFalse();
        inactiveListener.contextInitialized(event);
        verify(app, never()).addELResolver(any());

        // 2. Com configuração jakarta.i18n.* -> adiciona I18nElResolver
        Properties props = new Properties();
        props.setProperty("jakarta.i18n.default-locale", "pt-BR");
        BootConfiguration activeConfig = BootConfigurationTestHelper.fromProperties(props);
        I18nFacesApplicationListener activeListener = new I18nFacesApplicationListener(activeConfig, () -> app);
        assertThat(I18nFacesApplicationListener.isI18nActive(activeConfig)).isTrue();
        activeListener.contextInitialized(event);
        verify(app).addELResolver(any(I18nElResolver.class));
    }

    @Test
    void shouldHandleDefaultConstructorAndSupplierExceptionsGracefully() {
        I18nFacesApplicationListener defaultListener = new I18nFacesApplicationListener();
        defaultListener.contextInitialized(mock(ServletContextEvent.class));

        Properties props = new Properties();
        props.setProperty("jakarta.i18n.default-locale", "en-US");
        BootConfiguration activeConfig = BootConfigurationTestHelper.fromProperties(props);

        I18nFacesApplicationListener failingListener = new I18nFacesApplicationListener(activeConfig, () -> {
            throw new IllegalStateException("Faces not ready");
        });
        failingListener.contextInitialized(mock(ServletContextEvent.class));

        I18nFacesApplicationListener nullAppListener = new I18nFacesApplicationListener(activeConfig, () -> null);
        nullAppListener.contextInitialized(mock(ServletContextEvent.class));
    }

}
