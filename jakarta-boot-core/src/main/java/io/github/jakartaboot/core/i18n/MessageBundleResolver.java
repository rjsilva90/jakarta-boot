package io.github.jakartaboot.core.i18n;

import io.github.jakartaboot.core.config.BootConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolvedor de mensagens internacionalizadas (i18n) com leitura estrita em UTF-8 (RF11).
 */
public class MessageBundleResolver {

    public static final String DEFAULT_BASENAME = "messages";
    public static final String DEFAULT_BUNDLE_VAR = "msg";

    private final String basename;
    private final String bundleVar;
    private final Locale defaultLocale;
    private final List<Locale> supportedLocales;
    private final ClassLoader classLoader;
    private final Map<Locale, Properties> cache = new ConcurrentHashMap<>();

        // Construtor sem argumentos exigido pela especificação Jakarta CDI para proxies @ApplicationScoped
    protected MessageBundleResolver() {
        this.basename = DEFAULT_BASENAME;
        this.bundleVar = DEFAULT_BUNDLE_VAR;
        this.defaultLocale = Locale.getDefault();
        this.supportedLocales = List.of();
        this.classLoader = getClass().getClassLoader();
    }


    public MessageBundleResolver(BootConfiguration config) {
        this(config, Thread.currentThread().getContextClassLoader());
    }

    public MessageBundleResolver(BootConfiguration config, ClassLoader classLoader) {
        this.basename = config.getString("jakarta.i18n.basename", DEFAULT_BASENAME);
        this.bundleVar = config.getString("jakarta.i18n.bundle-var", DEFAULT_BUNDLE_VAR);
        String defaultLocaleTag = config.getString("jakarta.i18n.default-locale", "");
        this.defaultLocale = defaultLocaleTag.isBlank()
                ? Locale.getDefault()
                : Locale.forLanguageTag(defaultLocaleTag.trim());
        this.supportedLocales = parseSupportedLocales(config.getString("jakarta.i18n.supported-locales", ""));
        this.classLoader = classLoader != null ? classLoader : getClass().getClassLoader();
    }

    public String getBasename() {
        return basename;
    }

    public String getBundleVar() {
        return bundleVar;
    }

    public Locale getDefaultLocale() {
        return defaultLocale;
    }

    public List<Locale> getSupportedLocales() {
        return supportedLocales;
    }

    public boolean hasBundleAvailable() {
        return classLoader.getResource(basename.replace('.', '/') + ".properties") != null;
    }

    public String getMessage(String key, Locale locale, Object... args) {
        Locale effectiveLocale = resolveEffectiveLocale(locale);
        Properties props = loadPropertiesForLocale(effectiveLocale);
        String pattern = props.getProperty(key);
        if (pattern == null) {
            return "???" + key + "???";
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        return new MessageFormat(pattern, effectiveLocale).format(args);
    }

    public Optional<String> findRawMessage(String key, Locale locale) {
        Locale effectiveLocale = resolveEffectiveLocale(locale);
        return Optional.ofNullable(loadPropertiesForLocale(effectiveLocale).getProperty(key));
    }

    public Locale resolveEffectiveLocale(Locale requested) {
        if (requested == null) {
            return defaultLocale;
        }
        if (supportedLocales.isEmpty()) {
            return requested;
        }
        for (Locale supported : supportedLocales) {
            if (supported.equals(requested)) {
                return supported;
            }
        }
        for (Locale supported : supportedLocales) {
            if (supported.getLanguage().equalsIgnoreCase(requested.getLanguage())) {
                return supported;
            }
        }
        return defaultLocale;
    }

    Properties loadPropertiesForLocale(Locale locale) {
        return cache.computeIfAbsent(locale, loc -> {
            Properties merged = new Properties();
            String basePath = basename.replace('.', '/');

            // 1. Base default: messages.properties
            loadUtf8Properties(basePath + ".properties", merged);

            // 2. Idioma: messages_pt.properties
            if (!loc.getLanguage().isEmpty()) {
                loadUtf8Properties(basePath + "_" + loc.getLanguage() + ".properties", merged);
            }

            // 3. Idioma + País: messages_pt_BR.properties
            if (!loc.getLanguage().isEmpty() && !loc.getCountry().isEmpty()) {
                loadUtf8Properties(basePath + "_" + loc.getLanguage() + "_" + loc.getCountry() + ".properties", merged);
            }

            return merged;
        });
    }

    private void loadUtf8Properties(String resourcePath, Properties target) {
        try (InputStream is = classLoader.getResourceAsStream(resourcePath)) {
            if (is != null) {
                try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    target.load(reader);
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static List<Locale> parseSupportedLocales(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Locale::forLanguageTag)
                .toList();
    }
}
