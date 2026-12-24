package io.github.jakartaboot.core.config;

import io.github.jakartaboot.api.JakartaBootException;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.stream.Collectors;

public class BootConfiguration {

    private final Map<String, String> properties;
    private final List<String> activeProfiles;

    public BootConfiguration() {
        this(System.getProperties(), System.getenv(), Thread.currentThread().getContextClassLoader());
    }

    // Construtor package-private para injeção determinística nos testes unitários
    BootConfiguration(Properties sysProps, Map<String, String> envVars, ClassLoader classLoader) {
        Map<String, String> merged = new HashMap<>();

        // 1. Base: application.properties ou META-INF/microprofile-config.properties
        loadResource("application.properties", classLoader, merged);
        loadResource("META-INF/microprofile-config.properties", classLoader, merged);

        // 2. Descobre perfis ativos (antes de carregar arquivos específicos de perfil)
        String rawProfiles = resolveRawValue("jakarta.profiles.active", merged, envVars, sysProps);
        this.activeProfiles = parseProfiles(rawProfiles);

        // 3. Carrega application-{profile}.properties na ordem declarada
        for (String profile : activeProfiles) {
            loadResource("application-" + profile + ".properties", classLoader, merged);
        }

        // 4. Sobrescreve com Variáveis de Ambiente (JAKARTA_DATASOURCE_URL -> jakarta.datasource.url)
        envVars.forEach((key, value) -> {
            if (key.startsWith("JAKARTA_")) {
                String normalizedKey = key.toLowerCase(Locale.ROOT).replace('_', '.');
                merged.put(normalizedKey, value);
            }
        });

        // 5. Maior prioridade: System Properties (-Djakarta.datasource.url)
        sysProps.stringPropertyNames().forEach(key -> {
            if (key.startsWith("jakarta.")) {
                merged.put(key, sysProps.getProperty(key));
            }
        });

        // 6. Interpola placeholders ${VAR} e ${VAR:default}
        merged.replaceAll((key, value) -> resolvePlaceholders(value, merged, envVars, sysProps));

        this.properties = Collections.unmodifiableMap(merged);
    }

    private String resolvePlaceholders(
            String value,
            Map<String, String> mergedProps,
            Map<String, String> envVars,
            Properties sysProps
    ) {
        if (value == null || !value.contains("${")) {
            return value;
        }
        String result = value;
        int start;
        int maxDepth = 10;
        while ((start = result.indexOf("${")) != -1 && maxDepth-- > 0) {
            int end = result.indexOf('}', start + 2);
            if (end == -1) {
                break;
            }
            String expr = result.substring(start + 2, end);
            int colonIdx = expr.indexOf(':');
            String varName = colonIdx != -1 ? expr.substring(0, colonIdx).trim() : expr.trim();
            String defaultValue = colonIdx != -1 ? expr.substring(colonIdx + 1) : "";

            String resolved = sysProps.getProperty(varName);
            if (resolved == null) {
                resolved = envVars.get(varName);
            }
            if (resolved == null) {
                resolved = mergedProps.get(varName);
            }
            if (resolved == null) {
                resolved = defaultValue;
            }
            result = result.substring(0, start) + resolved + result.substring(end + 1);
        }
        return result;
    }

    private void loadResource(String path, ClassLoader loader, Map<String, String> target) {
        if (loader == null) return;
        try (InputStream is = loader.getResourceAsStream(path)) {
            if (is != null) {
                Properties props = new Properties();
                props.load(is);
                for (String name : props.stringPropertyNames()) {
                    target.put(name.trim(), props.getProperty(name).trim());
                }
            }
        } catch (IOException e) {
            throw new JakartaBootException("Falha ao ler arquivo de configuração: " + path, e);
        }
    }

    private String resolveRawValue(String key, Map<String, String> fileProps, Map<String, String> env, Properties sys) {
        if (sys.containsKey(key)) return sys.getProperty(key);
        String envKey = key.toUpperCase(Locale.ROOT).replace('.', '_');
        if (env.containsKey(envKey)) return env.get(envKey);
        return fileProps.get(key);
    }

    private List<String> parseProfiles(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public Optional<String> getString(String key) {
        return Optional.ofNullable(properties.get(key));
    }

    public String getString(String key, String defaultValue) {
        return properties.getOrDefault(key, defaultValue);
    }

    public int getInt(String key, int defaultValue) {
        String val = properties.get(key);
        if (val == null || val.isBlank()) return defaultValue;
        try {
            return Integer.parseInt(val);
        } catch (NumberFormatException e) {
            throw new JakartaBootException("Propriedade '" + key + "' exige um número inteiro, mas recebeu: " + val);
        }
    }

    public long getLong(String key, long defaultValue) {
        String val = properties.get(key);
        if (val == null || val.isBlank()) return defaultValue;
        try {
            return Long.parseLong(val);
        } catch (NumberFormatException e) {
            throw new JakartaBootException("Propriedade '" + key + "' exige um número longo, mas recebeu: " + val);
        }
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String val = properties.get(key);
        if (val == null || val.isBlank()) return defaultValue;
        return Boolean.parseBoolean(val);
    }

    public Map<String, String> getAllProperties() {
        return properties;
    }

    public List<String> getActiveProfiles() {
        return activeProfiles;
    }

    public Set<String> getKeysWithPrefix(String prefix) {
        return properties.keySet().stream()
                .filter(k -> k.startsWith(prefix))
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean isProductionProfile() {
        return activeProfiles.stream()
                .anyMatch(p -> "prod".equalsIgnoreCase(p) || "production".equalsIgnoreCase(p));
    }

    public Map<String, String> getMaskedProperties() {
        return io.github.jakartaboot.core.security.SecretMasker.maskAll(properties);
    }
}
