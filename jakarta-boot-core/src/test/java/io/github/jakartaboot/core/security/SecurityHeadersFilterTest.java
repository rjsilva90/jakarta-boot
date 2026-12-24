package io.github.jakartaboot.core.security;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.mockito.Mockito.*;

class SecurityHeadersFilterTest {

    @Test
    void shouldInjectDefaultSecurityHeadersAndHstsOnHttps() throws Exception {
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());
        SecurityHeadersFilter filter = new SecurityHeadersFilter(config);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);

        when(req.isSecure()).thenReturn(true);
        when(res.containsHeader(anyString())).thenReturn(false);

        filter.doFilter(req, res, chain);

        verify(res).setHeader("X-Content-Type-Options", "nosniff");
        verify(res).setHeader("X-Frame-Options", "SAMEORIGIN");
        verify(res).setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        verify(res).setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        verify(chain).doFilter(req, res);
    }

    @Test
    void shouldRespectCustomCspAndSkipWhenDisabled() throws Exception {
        Properties custom = new Properties();
        custom.setProperty("jakarta.security.headers.frame-options", "DENY");
        custom.setProperty("jakarta.security.headers.content-security-policy", "default-src 'self'");
        SecurityHeadersFilter customFilter = new SecurityHeadersFilter(BootConfigurationTestHelper.fromProperties(custom));

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        when(req.isSecure()).thenReturn(false);

        customFilter.doFilter(req, res, chain);

        verify(res).setHeader("X-Frame-Options", "DENY");
        verify(res).setHeader("Content-Security-Policy", "default-src 'self'");
        verify(res, never()).setHeader(eq("Strict-Transport-Security"), anyString());

        // Desabilitado
        Properties disabled = new Properties();
        disabled.setProperty("jakarta.security.headers.enabled", "false");
        SecurityHeadersFilter disabledFilter = new SecurityHeadersFilter(BootConfigurationTestHelper.fromProperties(disabled));
        HttpServletResponse res2 = mock(HttpServletResponse.class);

        disabledFilter.doFilter(req, res2, chain);
        verify(res2, never()).setHeader(anyString(), anyString());
    }
}
