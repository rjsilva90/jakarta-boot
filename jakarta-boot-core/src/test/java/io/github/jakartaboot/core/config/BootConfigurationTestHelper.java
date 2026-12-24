package io.github.jakartaboot.core.config;

import java.util.Map;
import java.util.Properties;

/**
 * Utilitário de teste para instanciar {@link BootConfiguration} de forma isolada
 * sem depender de variáveis de ambiente globais ou arquivos no classpath.
 */
public final class BootConfigurationTestHelper {

    private BootConfigurationTestHelper() {
    }

    public static BootConfiguration fromProperties(Properties properties) {
        return new BootConfiguration(
                properties,
                Map.of(),
                Thread.currentThread().getContextClassLoader()
        );
    }

    public static BootConfiguration fromPropertiesAndEnv(Properties properties, Map<String, String> env) {
        return new BootConfiguration(
                properties,
                env,
                Thread.currentThread().getContextClassLoader()
        );
    }
}

