package io.github.jakartaboot.core.i18n;

import java.util.AbstractMap;
import java.util.Locale;
import java.util.Set;

/**
 * Mapa somente-leitura exposto ao Expression Language ({@code #{msg['chave']}})
 * resolvendo textos no {@link Locale} ativo da requisição ou view Faces.
 */
public class I18nMessageMap extends AbstractMap<String, String> {

    private final MessageBundleResolver resolver;
    private final Locale locale;

    public I18nMessageMap() {
        this.resolver = null;
        this.locale = null;
    }

    public I18nMessageMap(MessageBundleResolver resolver, Locale locale) {
        this.resolver = resolver;
        this.locale = locale;
    }

    @Override
    public String get(Object key) {
        if (key == null) {
            return null;
        }
        return resolver.getMessage(key.toString(), locale);
    }

    @Override
    public Set<Entry<String, String>> entrySet() {
        return Set.of();
    }
}
