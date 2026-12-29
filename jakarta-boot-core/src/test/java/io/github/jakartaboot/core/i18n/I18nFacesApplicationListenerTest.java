package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import jakarta.faces.application.Application;
import jakarta.faces.event.PostConstructApplicationEvent;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class I18nFacesApplicationListenerTest {

    @Test
    void shouldRegisterElResolverOnlyWhenI18nIsConfigured() {
        Application app = mock(Application.class);
        PostConstructApplicationEvent event = new PostConstructApplicationEvent(app);

        // 1. Sem configuração jakarta.i18n.* -> não adiciona ELResolver
        BootConfiguration emptyConfig = BootConfigurationTestHelper.fromProperties(new Properties());
        I18nFacesApplicationListener inactiveListener = new I18nFacesApplicationListener(emptyConfig);
        assertThat(inactiveListener.isListenerForSource(app)).isTrue();
        inactiveListener.processEvent(event);
        verify(app, never()).addELResolver(any());

        // 2. Com configuração jakarta.i18n.* -> adiciona I18nElResolver
        Properties props = new Properties();
        props.setProperty("jakarta.i18n.default-locale", "pt-BR");
        BootConfiguration activeConfig = BootConfigurationTestHelper.fromProperties(props);
        I18nFacesApplicationListener activeListener = new I18nFacesApplicationListener(activeConfig);
        activeListener.processEvent(event);
        verify(app).addELResolver(any(I18nElResolver.class));
    }
}
