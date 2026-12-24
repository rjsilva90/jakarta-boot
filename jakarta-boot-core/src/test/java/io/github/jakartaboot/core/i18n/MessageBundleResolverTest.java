package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class MessageBundleResolverTest {

        @Test
        void shouldResolveDefaultAndSupportedLocales() {
                Properties props = new Properties();
                props.setProperty("jakarta.i18n.default-locale", "pt-BR");
                props.setProperty("jakarta.i18n.supported-locales", "pt-BR,en-US");
                props.setProperty("jakarta.i18n.bundle-var", "msg");

                BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);
                MessageBundleResolver resolver = new MessageBundleResolver(config);

                assertThat(resolver.getDefaultLocale()).isEqualTo(Locale.forLanguageTag("pt-BR"));
                assertThat(resolver.getSupportedLocales()).containsExactly(
                                Locale.forLanguageTag("pt-BR"),
                                Locale.forLanguageTag("en-US"));
                assertThat(resolver.resolveEffectiveLocale(Locale.forLanguageTag("en-GB")))
                                .isEqualTo(Locale.forLanguageTag("en-US"));
                assertThat(resolver.resolveEffectiveLocale(Locale.FRENCH))
                                .isEqualTo(Locale.forLanguageTag("pt-BR"));
                assertThat(resolver.getMessage("missing.key", Locale.ENGLISH))
                                .isEqualTo("???missing.key???");
        }

        @Test
        @SuppressWarnings("unchecked")
        void shouldExposeMessageMapThroughElResolver() {
                BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());
                MessageBundleResolver resolver = new MessageBundleResolver(config);
                I18nElResolver elResolver = new I18nElResolver(resolver);

                jakarta.el.ELContext context = org.mockito.Mockito.mock(jakarta.el.ELContext.class);

                assertThat(elResolver.isReadOnly(context, null, "msg")).isTrue();
                assertThat(elResolver.getType(context, null, "msg")).isEqualTo(I18nMessageMap.class);

                Object resolved = elResolver.getValue(context, null, "msg");
                assertThat(resolved).isInstanceOf(Map.class);
                Map<String, String> map = (Map<String, String>) resolved;
                assertThat(map.get("hello")).isEqualTo("???hello???");
        }

}
