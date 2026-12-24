package io.github.jakartaboot.core.faces;

import io.github.jakartaboot.core.config.BootConfiguration;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Traduz propriedades {@code jakarta.faces.<kebab-case>} do {@link BootConfiguration}
 * para os {@code context-param} nativos do Jakarta Faces 4.1 (Seção 8.4 do PRD v1.2).
 */
public final class FacesContextParamsMapper {

    public static final String PREFIX = "jakarta.faces.";
    public static final String WELCOME_FILES_KEY = "jakarta.faces.welcome-files";
    public static final String DEFAULT_RESOURCE_EXCLUDES = ".class .jsp .jspx .properties .yaml .yml .xml .sql";

    private static final Map<String, String> SPECIAL_MAPPINGS = Map.of(
            "jakarta.faces.validator.disable-default-bean-validator",
            "jakarta.faces.validator.DISABLE_DEFAULT_BEAN_VALIDATOR",
            "jakarta.faces.validator.enable-validate-whole-bean",
            "jakarta.faces.validator.ENABLE_VALIDATE_WHOLE_BEAN"
    );

    private static final Set<String> NON_CONTEXT_PARAM_KEYS = Set.of(
            WELCOME_FILES_KEY
    );

    private FacesContextParamsMapper() {
    }

    /**
     * Extrai e converte todas as propriedades {@code jakarta.faces.*} aplicáveis
     * como {@code init-param} do {@code ServletContext}.
     */
    public static Map<String, String> mapToServletContextParams(BootConfiguration config) {
        Map<String, String> result = new LinkedHashMap<>();

        // Padrões defensivos (Security by Default - RF10 / RNF05)
        result.put("jakarta.faces.RESOURCE_EXCLUDES", DEFAULT_RESOURCE_EXCLUDES);
        if (config.isProductionProfile()) {
            result.put("jakarta.faces.FACELETS_SKIP_COMMENTS", "true");
        }

        for (String key : config.getKeysWithPrefix(PREFIX)) {
            if (NON_CONTEXT_PARAM_KEYS.contains(key)) {
                continue;
            }
            config.getString(key).ifPresent(value -> {
                if (!value.isBlank()) {
                    result.put(toNativeParameterName(key), value);
                }
            });
        }

        return Map.copyOf(result);
    }

    /**
     * Converte uma chave {@code jakarta.faces.<kebab-case>} no nome de parâmetro
     * esperado pela especificação Jakarta Faces 4.1.
     */
    public static String toNativeParameterName(String propertyKey) {
        if (SPECIAL_MAPPINGS.containsKey(propertyKey)) {
            return SPECIAL_MAPPINGS.get(propertyKey);
        }
        if (!propertyKey.startsWith(PREFIX)) {
            return propertyKey;
        }
        String suffix = propertyKey.substring(PREFIX.length());
        String upperSnake = suffix.replace('-', '_').toUpperCase(Locale.ROOT);
        return PREFIX + upperSnake;
    }
}
