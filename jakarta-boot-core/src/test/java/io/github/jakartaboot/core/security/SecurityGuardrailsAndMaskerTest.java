package io.github.jakartaboot.core.security;

import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityGuardrailsAndMaskerTest {

        @Test
        void shouldMaskSensitivePropertiesInBootConfiguration() {
                Properties props = new Properties();
                props.setProperty("jakarta.datasource.url", "jdbc:postgresql://localhost:5432/app");
                props.setProperty("jakarta.datasource.password", "super-secret-123");
                props.setProperty("jakarta.security.oauth2.client-secret", "oidc-secret");
                props.setProperty("jakarta.faces.state-encryption-key", "base64-aes-key");
                props.setProperty("jakarta.profiles.active", "prod");

                BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);
                Map<String, String> masked = config.getMaskedProperties();

                assertThat(config.isProductionProfile()).isTrue();
                assertThat(masked)
                                .containsEntry("jakarta.datasource.url", "jdbc:postgresql://localhost:5432/app")
                                .containsEntry("jakarta.datasource.password", "******")
                                .containsEntry("jakarta.security.oauth2.client-secret", "******")
                                .containsEntry("jakarta.faces.state-encryption-key", "******");
        }

        @Test
        void shouldFailClosedWhenSecuredClassesExistWithoutOAuth2Issuer() {
                BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());

                assertThatThrownBy(() -> SecurityGuardrailsValidator.validate(config,
                                List.of("com.example.AdminResource")))
                                .isInstanceOf(JakartaBootException.class)
                                .hasMessageContaining("Fail-Closed");

                // Deve permitir quando explicitly desabilitado
                Properties override = new Properties();
                override.setProperty("jakarta.security.fail-on-unconfigured-roles", "false");
                SecurityGuardrailsValidator.validate(
                                BootConfigurationTestHelper.fromProperties(override),
                                List.of("com.example.AdminResource"));
        }

        @Test
        void shouldBlockDestructiveDdlAndInsecureFacesInProductionProfile() {
                Properties ddlProps = new Properties();
                ddlProps.setProperty("jakarta.profiles.active", "prod");
                ddlProps.setProperty("jakarta.jpa.ddl-auto", "create-drop");
                assertThatThrownBy(() -> SecurityGuardrailsValidator.validate(
                                BootConfigurationTestHelper.fromProperties(ddlProps), List.of()))
                                .isInstanceOf(JakartaBootException.class).hasMessageContaining("ddl-auto");

                Properties stageProps = new Properties();
                stageProps.setProperty("jakarta.profiles.active", "prod");
                stageProps.setProperty("jakarta.faces.project-stage", "Development");
                assertThatThrownBy(() -> SecurityGuardrailsValidator.validate(
                                BootConfigurationTestHelper.fromProperties(stageProps), List.of()))
                                .isInstanceOf(JakartaBootException.class).hasMessageContaining("Development");

                Properties clientStateProps = new Properties();
                clientStateProps.setProperty("jakarta.profiles.active", "prod");
                clientStateProps.setProperty("jakarta.faces.state-saving-method", "client");
                assertThatThrownBy(() -> SecurityGuardrailsValidator.validate(
                                BootConfigurationTestHelper.fromProperties(clientStateProps), List.of()))
                                .isInstanceOf(JakartaBootException.class).hasMessageContaining("state-encryption-key");
        }

        @Test
        void shouldAllowValidProductionConfiguration() {
                Properties validProd = new Properties();
                validProd.setProperty("jakarta.profiles.active", "prod");
                validProd.setProperty("jakarta.jpa.ddl-auto", "validate");
                validProd.setProperty("jakarta.faces.project-stage", "Production");
                validProd.setProperty("jakarta.faces.state-saving-method", "client");
                validProd.setProperty("jakarta.faces.state-encryption-key", "secret-key-256");
                validProd.setProperty("jakarta.security.oauth2.issuer-uri", "https://example.com");

                SecurityGuardrailsValidator.validate(
                                BootConfigurationTestHelper.fromProperties(validProd),
                                List.of("com.example.AdminResource"));
        }

        @Test
        void shouldInterpolatePlaceholdersWithEnvSysPropsAndDefaults() {
                Properties sysProps = new Properties();
                sysProps.setProperty("jakarta.datasource.url", "${DB_URL:jdbc:h2:mem:fallback}");
                sysProps.setProperty("jakarta.datasource.username", "${CUSTOM_USER}");
                sysProps.setProperty("jakarta.datasource.password", "${ENV_PASS:defaultPass}");
                sysProps.setProperty("jakarta.jpa.ddl-auto", "${UNCLOSED_PLACEHOLDER");
                sysProps.setProperty("CUSTOM_USER", "sysAdmin");

                BootConfiguration config = BootConfigurationTestHelper.fromPropertiesAndEnv(
                                sysProps,
                                Map.of("ENV_PASS", "envSecret123"));

                assertThat(config.getString("jakarta.datasource.url")).contains("jdbc:h2:mem:fallback");
                assertThat(config.getString("jakarta.datasource.username")).contains("sysAdmin");
                assertThat(config.getString("jakarta.datasource.password")).contains("envSecret123");
                assertThat(config.getString("jakarta.jpa.ddl-auto")).contains("${UNCLOSED_PLACEHOLDER");
        }

}
