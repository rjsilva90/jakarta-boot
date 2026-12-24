package io.github.jakartaboot.core.faces;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class FacesContextParamsMapperTest {

        @Test
        void shouldConvertKebabCaseKeysToNativeUpperSnakeCase() {
                assertThat(FacesContextParamsMapper.toNativeParameterName("jakarta.faces.project-stage"))
                                .isEqualTo("jakarta.faces.PROJECT_STAGE");
                assertThat(FacesContextParamsMapper.toNativeParameterName("jakarta.faces.state-saving-method"))
                                .isEqualTo("jakarta.faces.STATE_SAVING_METHOD");
                assertThat(FacesContextParamsMapper.toNativeParameterName(
                                "jakarta.faces.datetimeconverter-default-timezone-is-system-timezone"))
                                .isEqualTo("jakarta.faces.DATETIMECONVERTER_DEFAULT_TIMEZONE_IS_SYSTEM_TIMEZONE");
        }

        @Test
        void shouldHandleValidatorSpecialMappings() {
                assertThat(FacesContextParamsMapper
                                .toNativeParameterName("jakarta.faces.validator.disable-default-bean-validator"))
                                .isEqualTo("jakarta.faces.validator.DISABLE_DEFAULT_BEAN_VALIDATOR");
                assertThat(FacesContextParamsMapper
                                .toNativeParameterName("jakarta.faces.validator.enable-validate-whole-bean"))
                                .isEqualTo("jakarta.faces.validator.ENABLE_VALIDATE_WHOLE_BEAN");
        }

        @Test
        void shouldMapAllConfiguredFacesPropertiesAndIgnoreWelcomeFiles() {
                Properties sysProps = new Properties();
                sysProps.setProperty("jakarta.faces.project-stage", "Development");
                sysProps.setProperty("jakarta.faces.facelets-skip-comments", "true");
                sysProps.setProperty("jakarta.faces.welcome-files", "home.xhtml");
                sysProps.setProperty("jakarta.datasource.url", "jdbc:h2:mem:test");

                BootConfiguration config = BootConfigurationTestHelper.fromProperties(sysProps);
                Map<String, String> mapped = FacesContextParamsMapper.mapToServletContextParams(config);

                assertThat(mapped)
                                .containsEntry("jakarta.faces.PROJECT_STAGE", "Development")
                                .containsEntry("jakarta.faces.FACELETS_SKIP_COMMENTS", "true")
                                .doesNotContainKey("jakarta.faces.WELCOME_FILES")
                                .doesNotContainKey("jakarta.faces.welcome-files");
        }

        @Test
        void shouldReturnUnchangedKeyWithoutFacesPrefixAndIgnoreBlankValues() {
                assertThat(FacesContextParamsMapper.toNativeParameterName("custom.param.name"))
                                .isEqualTo("custom.param.name");

                Properties props = new Properties();
                props.setProperty("jakarta.faces.project-stage", "   ");
                props.setProperty("jakarta.faces.default-suffix", ".xhtml");

                BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);
                Map<String, String> mapped = FacesContextParamsMapper.mapToServletContextParams(config);

                assertThat(mapped)
                                .doesNotContainKey("jakarta.faces.PROJECT_STAGE")
                                .containsEntry("jakarta.faces.DEFAULT_SUFFIX", ".xhtml");
        }

}
