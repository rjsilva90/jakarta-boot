package io.github.jakartaboot.core.web;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.faces.FacesContextParamsMapper;
import io.github.jakartaboot.core.i18n.I18nFacesApplicationListener;
import io.github.jakartaboot.core.security.SecurityHeadersFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterRegistration;
import jakarta.servlet.ServletContainerInitializer;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRegistration;

import java.net.URL;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Configura automaticamente parâmetros de contexto Servlet ({@code RF01}) e
 * habilita o Jakarta Faces 4.1 em modo Zero-XML ({@code RF10}).
 */
public class JakartaBootServletContainerInitializer implements ServletContainerInitializer {

    private static final Logger LOG = Logger.getLogger(JakartaBootServletContainerInitializer.class.getName());

    public static final String SERVLET_CONTEXT_PARAM_PREFIX = "jakarta.servlet.context-params.";
    public static final String FACES_SERVLET_CLASS = "jakarta.faces.webapp.FacesServlet";
    public static final String FACES_SERVLET_NAME = "FacesServlet";

    private final BootConfiguration config;

    public JakartaBootServletContainerInitializer() {
        this(new BootConfiguration());
    }

    // Construtor package-private para testes unitários determinísticos
    JakartaBootServletContainerInitializer(BootConfiguration config) {
        this.config = config;
    }

    @Override
    public void onStartup(Set<Class<?>> c, ServletContext ctx) throws ServletException {
        ClassLoader cl = ctx.getClassLoader() != null
                ? ctx.getClassLoader()
                : Thread.currentThread().getContextClassLoader();

        configureNarayanaJtaIfPresent(cl);
        configureForwardHeadersStrategy(ctx);
        registerSecurityHeadersFilter(ctx);
        registerUtf8EncodingFilter(ctx);
        applyGenericServletContextParams(ctx);
        configureJakartaFacesIfAvailable(ctx);
    }

    private void configureNarayanaJtaIfPresent(ClassLoader cl) {
        if (new io.github.jakartaboot.core.runtime.RuntimeDetector()
                .detect() != io.github.jakartaboot.api.ServerType.TOMCAT) {
            return;
        }
        try {
            Class<?> jtaPropMgrClass = Class.forName("com.arjuna.ats.jta.common.jtaPropertyManager", true, cl);
            Object envBean = jtaPropMgrClass.getMethod("getJTAEnvironmentBean").invoke(null);
            Class<?> envBeanClass = envBean.getClass();
            envBeanClass.getMethod("setTransactionManagerClassName", String.class)
                    .invoke(envBean, "com.arjuna.ats.internal.jta.transaction.arjunacore.TransactionManagerImple");
            envBeanClass.getMethod("setUserTransactionClassName", String.class)
                    .invoke(envBean, "com.arjuna.ats.internal.jta.transaction.arjunacore.UserTransactionImple");
            envBeanClass.getMethod("setTransactionSynchronizationRegistryClassName", String.class)
                    .invoke(envBean,
                            "com.arjuna.ats.internal.jta.transaction.arjunacore.TransactionSynchronizationRegistryImple");
        } catch (Exception ignored) {
            // Narayana ausente no classpath
        }
    }

    private void configureForwardHeadersStrategy(ServletContext ctx) {
        String strategy = config.getString("jakarta.server.forward-headers-strategy", "none").trim().toLowerCase();
        ctx.setAttribute("jakarta.boot.server.forward-headers-strategy", strategy);
    }

    private void registerSecurityHeadersFilter(ServletContext ctx) {
        FilterRegistration.Dynamic filter = ctx.addFilter("JakartaBootSecurityHeadersFilter",
                new SecurityHeadersFilter(config));
        if (filter != null) {
            filter.addMappingForUrlPatterns(
                    EnumSet.of(DispatcherType.REQUEST, DispatcherType.FORWARD, DispatcherType.ERROR),
                    false,
                    "/*");
        }
    }

    private void registerUtf8EncodingFilter(ServletContext ctx) {
        FilterRegistration.Dynamic filter = ctx.addFilter("JakartaBootUtf8Filter", Utf8CharacterEncodingFilter.class);
        if (filter != null) {
            filter.addMappingForUrlPatterns(
                    EnumSet.of(DispatcherType.REQUEST, DispatcherType.FORWARD, DispatcherType.ERROR),
                    false,
                    "/*");
        }
    }

    private void applyGenericServletContextParams(ServletContext ctx) {
        for (String key : config.getKeysWithPrefix(SERVLET_CONTEXT_PARAM_PREFIX)) {
            String paramName = key.substring(SERVLET_CONTEXT_PARAM_PREFIX.length());
            if (!paramName.isBlank()) {
                config.getString(key).ifPresent(val -> ctx.setInitParameter(paramName, val));
            }
        }
    }

    private void configureJakartaFacesIfAvailable(ServletContext ctx) {
        ClassLoader cl = ctx.getClassLoader() != null
                ? ctx.getClassLoader()
                : Thread.currentThread().getContextClassLoader();

        if (!isFacesPresentOnClasspath(cl)) {
            return;
        }

        boolean hasFacesConfig = !config.getKeysWithPrefix(FacesContextParamsMapper.PREFIX).isEmpty();
        boolean hasXhtmlViews = hasXhtmlResources(ctx, cl);

        if (!hasFacesConfig && !hasXhtmlViews) {
            return;
        }

        // 1. Injeta parâmetros traduzidos jakarta.faces.<UPPER_SNAKE_CASE>
        Map<String, String> facesParams = FacesContextParamsMapper.mapToServletContextParams(config);
        facesParams.forEach(ctx::setInitParameter);

        // 2. Registra FacesServlet programaticamente se ainda não estiver registrado
        if (!isFacesServletRegistered(ctx)) {
            ServletRegistration.Dynamic registration = ctx.addServlet(FACES_SERVLET_NAME, FACES_SERVLET_CLASS);
            if (registration != null) {
                registration.setLoadOnStartup(1);
                registration.addMapping("*.xhtml");
                LOG.info("Jakarta Boot: FacesServlet registrado automaticamente (*.xhtml).");
            }
        }

        // 3. Registra WelcomeFileFilter para encaminhar "/" -> welcome-files (ou
        // index.xhtml)
        registerWelcomeFileFilter(ctx);

        // 4. Registra ELResolver de i18n (#{msg}) no ciclo de vida do Faces apenas se
        // i18n estiver ativo (RF11)
        if (I18nFacesApplicationListener.isI18nActive(config)) {
            ctx.addListener(new I18nFacesApplicationListener(config));
        }
    }

    private void registerWelcomeFileFilter(ServletContext ctx) {
        FilterRegistration.Dynamic filter = ctx.addFilter("JakartaBootWelcomeFileFilter",
                new WelcomeFileFilter(config));
        if (filter != null) {
            filter.addMappingForUrlPatterns(
                    EnumSet.of(DispatcherType.REQUEST),
                    true,
                    "/*");
        }
    }

    boolean isFacesPresentOnClasspath(ClassLoader cl) {
        try {
            Class.forName(FACES_SERVLET_CLASS, false, cl);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private boolean isFacesServletRegistered(ServletContext ctx) {
        Map<String, ? extends ServletRegistration> registrations = ctx.getServletRegistrations();
        if (registrations == null) {
            return false;
        }
        return registrations.values().stream()
                .anyMatch(reg -> FACES_SERVLET_CLASS.equals(reg.getClassName()));
    }

    private boolean hasXhtmlResources(ServletContext ctx, ClassLoader cl) {
        Set<String> rootPaths = ctx.getResourcePaths("/");
        if (containsXhtml(ctx, rootPaths)) {
            return true;
        }
        URL metaInfResources = cl != null ? cl.getResource("META-INF/resources") : null;
        return metaInfResources != null;
    }

    private boolean containsXhtml(ServletContext ctx, Set<String> paths) {
        if (paths == null || paths.isEmpty()) {
            return false;
        }
        for (String path : paths) {
            if (path.endsWith(".xhtml")) {
                return true;
            }
            if (path.endsWith("/") && !path.startsWith("/WEB-INF/") && !path.startsWith("/META-INF/")) {
                if (containsXhtml(ctx, ctx.getResourcePaths(path))) {
                    return true;
                }
            }
        }
        return false;
    }
}
