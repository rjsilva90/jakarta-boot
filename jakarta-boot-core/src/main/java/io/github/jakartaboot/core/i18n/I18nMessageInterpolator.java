package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;
import jakarta.validation.MessageInterpolator;
import jakarta.validation.Validation;

import java.util.Locale;
import java.util.Optional;

/**
 * Unifica o catálogo i18n do Jakarta Boot ({@link MessageBundleResolver})
 * com o Jakarta Bean Validation 3.1 (RF11).
 */
public class I18nMessageInterpolator implements MessageInterpolator {

    private final MessageBundleResolver resolver;
    private final MessageInterpolator delegate;

    public I18nMessageInterpolator() {
        this(new MessageBundleResolver(new BootConfiguration()), resolveDefaultDelegate());
    }

    public I18nMessageInterpolator(MessageBundleResolver resolver, MessageInterpolator delegate) {
        this.resolver = resolver;
        this.delegate = delegate;
    }

    @Override
    public String interpolate(String messageTemplate, Context context) {
        return interpolate(messageTemplate, context, resolver.getDefaultLocale());
    }

    @Override
    public String interpolate(String messageTemplate, Context context, Locale locale) {
        if (messageTemplate != null && messageTemplate.startsWith("{") && messageTemplate.endsWith("}")) {
            String key = messageTemplate.substring(1, messageTemplate.length() - 1);
            Optional<String> custom = resolver.findRawMessage(key, locale);
            if (custom.isPresent()) {
                return delegate != null
                        ? delegate.interpolate(custom.get(), context, locale)
                        : custom.get();
            }
        }
        return delegate != null
                ? delegate.interpolate(messageTemplate, context, locale)
                : messageTemplate;
    }

    private static MessageInterpolator resolveDefaultDelegate() {
        try {
            return Validation.byDefaultProvider().configure().getDefaultMessageInterpolator();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
