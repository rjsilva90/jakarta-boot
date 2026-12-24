package io.github.jakartaboot.core.security;

import io.github.jakartaboot.core.config.BootConfiguration;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Injeta cabeçalhos de segurança HTTP padrão (Security by Default - RNF05).
 */
public class SecurityHeadersFilter implements Filter {

    private final boolean enabled;
    private final String frameOptions;
    private final String referrerPolicy;
    private final String contentSecurityPolicy;
    private final boolean hstsEnabled;

    public SecurityHeadersFilter() {
        this(new BootConfiguration());
    }

    public SecurityHeadersFilter(BootConfiguration config) {
        this.enabled = config.getBoolean("jakarta.security.headers.enabled", true);
        this.frameOptions = config.getString("jakarta.security.headers.frame-options", "SAMEORIGIN");
        this.referrerPolicy = config.getString("jakarta.security.headers.referrer-policy", "strict-origin-when-cross-origin");
        this.contentSecurityPolicy = config.getString("jakarta.security.headers.content-security-policy", "");
        this.hstsEnabled = config.getBoolean("jakarta.security.headers.hsts-enabled", true);
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (enabled && response instanceof HttpServletResponse httpResponse) {
            setHeaderIfAbsent(httpResponse, "X-Content-Type-Options", "nosniff");
            if (!frameOptions.isBlank() && !"disabled".equalsIgnoreCase(frameOptions)) {
                setHeaderIfAbsent(httpResponse, "X-Frame-Options", frameOptions);
            }
            if (!referrerPolicy.isBlank() && !"disabled".equalsIgnoreCase(referrerPolicy)) {
                setHeaderIfAbsent(httpResponse, "Referrer-Policy", referrerPolicy);
            }
            if (!contentSecurityPolicy.isBlank()) {
                setHeaderIfAbsent(httpResponse, "Content-Security-Policy", contentSecurityPolicy);
            }
            if (hstsEnabled && request instanceof HttpServletRequest httpRequest && httpRequest.isSecure()) {
                setHeaderIfAbsent(httpResponse, "Strict-Transport-Security", "max-age=31536000; includeSubDomains");
            }
        }
        chain.doFilter(request, response);
    }

    private static void setHeaderIfAbsent(HttpServletResponse response, String name, String value) {
        if (!response.containsHeader(name)) {
            response.setHeader(name, value);
        }
    }
}
