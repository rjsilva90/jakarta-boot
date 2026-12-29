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

        @Test
        void shouldLoadUtf8BundlesAndFormatArguments(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir)
                        throws Exception {
                java.nio.file.Files.writeString(
                                tempDir.resolve("messages.properties"),
                                "saudacao=Olá, {0}!\nchave.base=Base\n",
                                java.nio.charset.StandardCharsets.UTF_8);
                java.nio.file.Files.writeString(
                                tempDir.resolve("messages_pt.properties"),
                                "chave.idioma=Português\n",
                                java.nio.charset.StandardCharsets.UTF_8);
                java.nio.file.Files.writeString(
                                tempDir.resolve("messages_pt_BR.properties"),
                                "chave.pais=Brasil\n",
                                java.nio.charset.StandardCharsets.UTF_8);

                try (var urlCl = new java.net.URLClassLoader(
                                new java.net.URL[] { tempDir.toUri().toURL() },
                                getClass().getClassLoader())) {
                        BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());
                        MessageBundleResolver resolver = new MessageBundleResolver(config, urlCl);

                        assertThat(resolver.hasBundleAvailable()).isTrue();
                        assertThat(resolver.getBasename()).isEqualTo("messages");
                        assertThat(resolver.getBundleVar()).isEqualTo("msg");

                        Locale ptBr = Locale.forLanguageTag("pt-BR");
                        assertThat(resolver.getMessage("saudacao", ptBr, "Maria")).isEqualTo("Olá, Maria!");
                        assertThat(resolver.getMessage("chave.base", ptBr)).isEqualTo("Base");
                        assertThat(resolver.getMessage("chave.idioma", ptBr)).isEqualTo("Português");
                        assertThat(resolver.getMessage("chave.pais", ptBr)).isEqualTo("Brasil");
                        assertThat(resolver.findRawMessage("chave.pais", ptBr)).contains("Brasil");
                }
        }

}
