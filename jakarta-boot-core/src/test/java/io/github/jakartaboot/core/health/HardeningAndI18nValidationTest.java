package io.github.jakartaboot.core.health;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import io.github.jakartaboot.core.i18n.I18nMessageInterpolator;
import io.github.jakartaboot.core.i18n.MessageBundleResolver;
import io.github.jakartaboot.core.jdbc.DataSourceRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.MessageInterpolator;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class HardeningAndI18nValidationTest {

    @Test
    void shouldCacheReadinessReportWithinConfiguredTtl() throws Exception {
        DataSourceRegistry registry = mock(DataSourceRegistry.class);
        DataSourceConfig cfg = mock(DataSourceConfig.class);
        when(cfg.name()).thenReturn("default");
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        when(ds.getConnection()).thenReturn(conn);
        when(conn.isValid(2)).thenReturn(true);
        when(registry.getAllConfigs()).thenReturn(List.of(cfg));
        when(registry.getDataSource("default")).thenReturn(ds);

        Properties props = new Properties();
        props.setProperty("jakarta.health.cache-ttl", "10s");
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);

        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-22T20:00:00Z"), ZoneOffset.UTC);
        HealthCheckEvaluator evaluator = new HealthCheckEvaluator(registry, config, fixedClock);

        assertThat(evaluator.checkReadiness().up()).isTrue();
        assertThat(evaluator.checkReadiness().up()).isTrue();

        // Deve ter consultado o DataSource apenas uma vez graças ao cache TTL
        verify(registry, times(1)).getDataSource("default");
    }

    @Test
    void shouldProtectHealthEndpointInProductionAndByRole() {
        Properties prodProps = new Properties();
        prodProps.setProperty("jakarta.profiles.active", "prod");
        BootConfiguration prodConfig = BootConfigurationTestHelper.fromProperties(prodProps);

        HttpServletRequest publicReq = mock(HttpServletRequest.class);
        when(publicReq.getRemoteAddr()).thenReturn("8.8.8.8");
        assertThat(HealthCheckServlet.isAccessAllowed(publicReq, prodConfig)).isFalse();

        HttpServletRequest localReq = mock(HttpServletRequest.class);
        when(localReq.getRemoteAddr()).thenReturn("127.0.0.1");
        assertThat(HealthCheckServlet.isAccessAllowed(localReq, prodConfig)).isTrue();

        // Com role exigida
        Properties roleProps = new Properties();
        roleProps.setProperty("jakarta.health.security.roles", "MONITORING");
        BootConfiguration roleConfig = BootConfigurationTestHelper.fromProperties(roleProps);
        when(localReq.isUserInRole("MONITORING")).thenReturn(false);
        assertThat(HealthCheckServlet.isAccessAllowed(localReq, roleConfig)).isFalse();
        when(localReq.isUserInRole("MONITORING")).thenReturn(true);
        assertThat(HealthCheckServlet.isAccessAllowed(localReq, roleConfig)).isTrue();
    }

    @Test
    void shouldInterpolateValidationKeysFromMessageBundleResolver() {
        MessageBundleResolver resolver = mock(MessageBundleResolver.class);
        when(resolver.getDefaultLocale()).thenReturn(Locale.forLanguageTag("pt-BR"));
        when(resolver.findRawMessage("user.email.invalid", Locale.forLanguageTag("pt-BR")))
                .thenReturn(Optional.of("E-mail inválido"));

        MessageInterpolator delegate = mock(MessageInterpolator.class);
        when(delegate.interpolate(eq("E-mail inválido"), any(), any())).thenReturn("E-mail inválido");
        when(delegate.interpolate(eq("{jakarta.validation.constraints.NotNull.message}"), any(), any()))
                .thenReturn("must not be null");

        I18nMessageInterpolator interpolator = new I18nMessageInterpolator(resolver, delegate);

        assertThat(interpolator.interpolate("{user.email.invalid}", null)).isEqualTo("E-mail inválido");
        assertThat(interpolator.interpolate("{jakarta.validation.constraints.NotNull.message}", null))
                .isEqualTo("must not be null");
    }
}
