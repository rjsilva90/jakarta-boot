package io.github.jakartaboot.core.web;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.faces.FacesContextParamsMapper;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.MalformedURLException;
import java.util.Arrays;
import java.util.List;

/**
 * Encaminha (forward interno) requisições feitas à raiz da aplicação ("/")
 * para a página configurada em {@code jakarta.faces.welcome-files} ou {@code index.xhtml} por padrão (RF10 / Seção 8.5.1).
 */
public class WelcomeFileFilter implements Filter {

    public static final String DEFAULT_WELCOME_FILE = "index.xhtml";

    private final List<String> welcomeFiles;

    public WelcomeFileFilter() {
        this(new BootConfiguration());
    }

    public WelcomeFileFilter(BootConfiguration config) {
        String raw = config.getString(FacesContextParamsMapper.WELCOME_FILES_KEY, DEFAULT_WELCOME_FILE);
        this.welcomeFiles = parseWelcomeFiles(raw);
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (request instanceof HttpServletRequest httpReq && response instanceof HttpServletResponse httpResp) {
            String method = httpReq.getMethod();
            if (("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)) && isRootRequest(httpReq)) {
                String resolvedTarget = resolveFirstExistingWelcomeFile(httpReq.getServletContext());
                if (resolvedTarget != null) {
                    httpReq.getRequestDispatcher(resolvedTarget).forward(httpReq, httpResp);
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }

    private boolean isRootRequest(HttpServletRequest req) {
        String contextPath = req.getContextPath() != null ? req.getContextPath() : "";
        String requestUri = req.getRequestURI();
        if (requestUri == null) {
            return false;
        }
        String relativePath = requestUri.startsWith(contextPath)
                ? requestUri.substring(contextPath.length())
                : requestUri;
        return relativePath.isEmpty() || "/".equals(relativePath);
    }

    private String resolveFirstExistingWelcomeFile(ServletContext ctx) {
        if (ctx == null) {
            return null;
        }
        for (String candidate : welcomeFiles) {
            String normalized = candidate.startsWith("/") ? candidate : "/" + candidate;
            try {
                if (ctx.getResource(normalized) != null || hasMetaInfResource(ctx, normalized)) {
                    return normalized;
                }
            } catch (MalformedURLException ignored) {
                // Ignora entrada malformada e tenta a próxima
            }
        }
        return null;
    }

    private boolean hasMetaInfResource(ServletContext ctx, String normalizedPath) {
        ClassLoader cl = ctx.getClassLoader() != null
                ? ctx.getClassLoader()
                : Thread.currentThread().getContextClassLoader();
        return cl != null && cl.getResource("META-INF/resources" + normalizedPath) != null;
    }

    static List<String> parseWelcomeFiles(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of(DEFAULT_WELCOME_FILE);
        }
        List<String> parsed = Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return parsed.isEmpty() ? List.of(DEFAULT_WELCOME_FILE) : parsed;
    }
}
