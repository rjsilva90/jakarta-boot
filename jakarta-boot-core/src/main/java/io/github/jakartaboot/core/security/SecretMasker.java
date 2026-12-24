package io.github.jakartaboot.core.security;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mascara valores de propriedades sensíveis (senhas, segredos, tokens e chaves)
 * para evitar vazamento em logs ou dumps de diagnóstico (RF01 / RNF05).
 */
public final class SecretMasker {

    public static final String MASK = "******";

    private static final List<String> SENSITIVE_SEGMENTS = List.of(
            "password",
            "secret",
            "token",
            "key",
            "credential",
            "passphrase"
    );

    private SecretMasker() {
    }

    public static boolean isSensitiveKey(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        String normalized = key.toLowerCase(Locale.ROOT);
        for (String segment : SENSITIVE_SEGMENTS) {
            if (normalized.contains(segment)) {
                return true;
            }
        }
        return false;
    }

    public static String mask(String key, String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        return isSensitiveKey(key) ? MASK : value;
    }

    public static Map<String, String> maskAll(Map<String, String> properties) {
        if (properties == null || properties.isEmpty()) {
            return Map.of();
        }
        Map<String, String> masked = new LinkedHashMap<>(properties.size());
        properties.forEach((k, v) -> masked.put(k, mask(k, v)));
        return Map.copyOf(masked);
    }
}
