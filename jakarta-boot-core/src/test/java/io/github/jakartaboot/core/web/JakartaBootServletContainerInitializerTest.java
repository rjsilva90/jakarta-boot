package io.github.jakartaboot.core.web;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterRegistration;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.Servlet;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletRegistration;
import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.SessionTrackingMode;
import jakarta.servlet.descriptor.JspConfigDescriptor;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.net.URL;
import java.util.Collections;
import java.util.Enumeration;
import java.util.EventListener;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class JakartaBootServletContainerInitializerTest {

    @Test
    void shouldApplyGenericServletContextParams() throws Exception {
        Properties props = new Properties();
        props.setProperty("jakarta.servlet.context-params.primefaces.THEME", "saga");
        props.setProperty("jakarta.servlet.context-params.custom.FLAG", "enabled");

        BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);
        JakartaBootServletContainerInitializer initializer = new JakartaBootServletContainerInitializer(config);

        ServletContext ctx = mock(ServletContext.class);
        when(ctx.getClassLoader()).thenReturn(getClass().getClassLoader());

        initializer.onStartup(Set.of(), ctx);

        verify(ctx).setInitParameter("primefaces.THEME", "saga");
        verify(ctx).setInitParameter("custom.FLAG", "enabled");
    }

    @Test
    void shouldRegisterFacesServletAndParamsWhenXhtmlExists() throws Exception {
        Properties props = new Properties();
        props.setProperty("jakarta.faces.project-stage", "Development");
        props.setProperty("jakarta.faces.welcome-files", "index.xhtml");

        BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);
        JakartaBootServletContainerInitializer initializer = new JakartaBootServletContainerInitializer(config) {
            @Override
            boolean isFacesPresentOnClasspath(ClassLoader cl) {
                return true;
            }
        };

        ServletContext ctx = mock(ServletContext.class);
        ServletRegistration.Dynamic registration = mock(ServletRegistration.Dynamic.class);
        FilterRegistration.Dynamic welcomeFilterRegistration = mock(FilterRegistration.Dynamic.class);
        when(ctx.getClassLoader()).thenReturn(getClass().getClassLoader());
        when(ctx.getResourcePaths("/")).thenReturn(Set.of("/index.xhtml", "/WEB-INF/"));
        when(ctx.getServletRegistrations()).thenReturn(Map.of());
        when(ctx.addServlet("FacesServlet", "jakarta.faces.webapp.FacesServlet")).thenReturn(registration);
        when(ctx.addFilter(eq("JakartaBootWelcomeFileFilter"), any(WelcomeFileFilter.class)))
                .thenReturn(welcomeFilterRegistration);

        initializer.onStartup(Set.of(), ctx);

        verify(ctx).setInitParameter("jakarta.faces.PROJECT_STAGE", "Development");
        verify(ctx).addServlet("FacesServlet", "jakarta.faces.webapp.FacesServlet");
        verify(registration).setLoadOnStartup(1);
        verify(registration).addMapping("*.xhtml");

        verify(ctx).addFilter(eq("JakartaBootWelcomeFileFilter"), any(WelcomeFileFilter.class));
        verify(welcomeFilterRegistration).addMappingForUrlPatterns(
                java.util.EnumSet.of(jakarta.servlet.DispatcherType.REQUEST),
                true,
                "/*");
    }

    @Test
    void shouldSkipDuplicateRegistrationWhenFacesServletAlreadyRegistered() throws Exception {
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());
        JakartaBootServletContainerInitializer initializer = new JakartaBootServletContainerInitializer(config) {
            @Override
            boolean isFacesPresentOnClasspath(ClassLoader cl) {
                return true;
            }
        };

        ServletContext ctx = mock(ServletContext.class);
        ServletRegistration existingReg = mock(ServletRegistration.class);
        when(existingReg.getClassName()).thenReturn("jakarta.faces.webapp.FacesServlet");
        when(ctx.getClassLoader()).thenReturn(getClass().getClassLoader());
        when(ctx.getResourcePaths("/")).thenReturn(Set.of("/pages/"));
        when(ctx.getResourcePaths("/pages/")).thenReturn(Set.of("/pages/home.xhtml"));
        doReturn(Map.of("Faces", existingReg)).when(ctx).getServletRegistrations();

        initializer.onStartup(Set.of(), ctx);

        verify(ctx, never()).addServlet(anyString(), anyString());
    }

    @Test
    void shouldSkipFacesConfigurationWhenFacesNotOnClasspath() throws Exception {
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());
        JakartaBootServletContainerInitializer initializer = new JakartaBootServletContainerInitializer(config) {
            @Override
            boolean isFacesPresentOnClasspath(ClassLoader cl) {
                return false;
            }
        };

        ServletContext ctx = mock(ServletContext.class);
        when(ctx.getClassLoader()).thenReturn(getClass().getClassLoader());

        initializer.onStartup(Set.of(), ctx);

        verify(ctx, never()).addServlet(anyString(), anyString());
    }

    @Test
    void shouldSkipFacesConfigurationWhenNoXhtmlAndNoFacesPropertiesExist() throws Exception {
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());
        JakartaBootServletContainerInitializer initializer = new JakartaBootServletContainerInitializer(config) {
            @Override
            boolean isFacesPresentOnClasspath(ClassLoader cl) {
                return true;
            }
        };

        ServletContext ctx = mock(ServletContext.class);
        when(ctx.getClassLoader()).thenReturn(getClass().getClassLoader());
        when(ctx.getResourcePaths("/")).thenReturn(Set.of("/index.html", "/assets/"));
        when(ctx.getResourcePaths("/assets/")).thenReturn(Set.of());

        initializer.onStartup(Set.of(), ctx);

        verify(ctx, never()).addServlet(anyString(), anyString());
    }

    static class FakeNamingResources {
        public void addResource(org.apache.tomcat.util.descriptor.web.ContextResource res) {
        }
    }

    static class FakeStandardContext {
        public FakeNamingResources getNamingResources() {
            return new FakeNamingResources();
        }
    }

    static class FakeApplicationContext {
        public FakeStandardContext getContext() {
            return new FakeStandardContext();
        }
    }

    static class FakeApplicationContextFacade {
        @SuppressWarnings("unused")
        private final FakeApplicationContext context = new FakeApplicationContext();
    }

    static ServletContext createFakeTomcatServletContext(ClassLoader cl) {
        class TomcatContextWrapper implements ServletContext {
            @SuppressWarnings("unused")
            private final FakeApplicationContextFacade context = new FakeApplicationContextFacade();

            @Override
            public ClassLoader getClassLoader() {
                return cl;
            }

            @Override
            public String getContextPath() {
                return "";
            }

            @Override
            public ServletContext getContext(String uripath) {
                return null;
            }

            @Override
            public int getMajorVersion() {
                return 6;
            }

            @Override
            public int getMinorVersion() {
                return 1;
            }

            @Override
            public int getEffectiveMajorVersion() {
                return 6;
            }

            @Override
            public int getEffectiveMinorVersion() {
                return 1;
            }

            @Override
            public String getMimeType(String file) {
                return null;
            }

            @Override
            public Set<String> getResourcePaths(String path) {
                return null;
            }

            @Override
            public URL getResource(String path) {
                return null;
            }

            @Override
            public InputStream getResourceAsStream(String path) {
                return null;
            }

            @Override
            public RequestDispatcher getRequestDispatcher(String path) {
                return null;
            }

            @Override
            public RequestDispatcher getNamedDispatcher(String name) {
                return null;
            }

            @Override
            public void log(String msg) {
            }

            @Override
            public void log(String message, Throwable throwable) {
            }

            @Override
            public String getRealPath(String path) {
                return null;
            }

            @Override
            public String getServerInfo() {
                return "Apache Tomcat/11.0.30";
            }

            @Override
            public String getInitParameter(String name) {
                return null;
            }

            @Override
            public Enumeration<String> getInitParameterNames() {
                return Collections.emptyEnumeration();
            }

            @Override
            public boolean setInitParameter(String name, String value) {
                return true;
            }

            @Override
            public Object getAttribute(String name) {
                return null;
            }

            @Override
            public Enumeration<String> getAttributeNames() {
                return Collections.emptyEnumeration();
            }

            @Override
            public void setAttribute(String name, Object object) {
            }

            @Override
            public void removeAttribute(String name) {
            }

            @Override
            public String getServletContextName() {
                return "test";
            }

            @Override
            public ServletRegistration.Dynamic addServlet(String servletName, String className) {
                return null;
            }

            @Override
            public ServletRegistration.Dynamic addServlet(String servletName, Servlet servlet) {
                return null;
            }

            @Override
            public ServletRegistration.Dynamic addServlet(String servletName, Class<? extends Servlet> servletClass) {
                return null;
            }

            @Override
            public ServletRegistration.Dynamic addJspFile(String servletName, String jspFile) {
                return null;
            }

            @Override
            public <T extends Servlet> T createServlet(Class<T> clazz) {
                return null;
            }

            @Override
            public ServletRegistration getServletRegistration(String servletName) {
                return null;
            }

            @Override
            public Map<String, ? extends ServletRegistration> getServletRegistrations() {
                return Map.of();
            }

            @Override
            public FilterRegistration.Dynamic addFilter(String filterName, String className) {
                return null;
            }

            @Override
            public FilterRegistration.Dynamic addFilter(String filterName, Filter filter) {
                return null;
            }

            @Override
            public FilterRegistration.Dynamic addFilter(String filterName, Class<? extends Filter> filterClass) {
                return null;
            }

            @Override
            public <T extends Filter> T createFilter(Class<T> clazz) {
                return null;
            }

            @Override
            public FilterRegistration getFilterRegistration(String filterName) {
                return null;
            }

            @Override
            public Map<String, ? extends FilterRegistration> getFilterRegistrations() {
                return Map.of();
            }

            @Override
            public SessionCookieConfig getSessionCookieConfig() {
                return null;
            }

            @Override
            public void setSessionTrackingModes(Set<SessionTrackingMode> sessionTrackingModes) {
            }

            @Override
            public Set<SessionTrackingMode> getDefaultSessionTrackingModes() {
                return Set.of();
            }

            @Override
            public Set<SessionTrackingMode> getEffectiveSessionTrackingModes() {
                return Set.of();
            }

            @Override
            public void addListener(String className) {
            }

            @Override
            public <T extends EventListener> void addListener(T t) {
            }

            @Override
            public void addListener(Class<? extends EventListener> listenerClass) {
            }

            @Override
            public <T extends EventListener> T createListener(Class<T> clazz) {
                return null;
            }

            @Override
            public JspConfigDescriptor getJspConfigDescriptor() {
                return null;
            }

            @Override
            public void declareRoles(String... roleNames) {
            }

            @Override
            public String getVirtualServerName() {
                return "localhost";
            }

            @Override
            public int getSessionTimeout() {
                return 30;
            }

            @Override
            public void setSessionTimeout(int sessionTimeout) {
            }

            @Override
            public String getRequestCharacterEncoding() {
                return "UTF-8";
            }

            @Override
            public void setRequestCharacterEncoding(String encoding) {
            }

            @Override
            public String getResponseCharacterEncoding() {
                return "UTF-8";
            }

            @Override
            public void setResponseCharacterEncoding(String encoding) {
            }
        }
        return new TomcatContextWrapper();
    }

    @Test
    void shouldCoverAllNarayanaJtaBranches() throws Exception {
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());
        JakartaBootServletContainerInitializer initializer = new JakartaBootServletContainerInitializer(config);

        // 1. Cobre retorno antecipado quando não é Tomcat
        ServletContext nonTomcatCtx = mock(ServletContext.class);
        when(nonTomcatCtx.getClassLoader()).thenReturn(getClass().getClassLoader());
        initializer.onStartup(Set.of(), nonTomcatCtx);

        String prevCatalinaHome = System.getProperty("catalina.home");
        System.setProperty("catalina.home", "/tmp/tomcat-test");
        try {
            // 2. Cobre ClassNotFoundException (Tomcat sem Narayana)
            ClassLoader withoutNarayanaCl = new ClassLoader(getClass().getClassLoader()) {
                @Override
                public Class<?> loadClass(String name) throws ClassNotFoundException {
                    if (name.startsWith("com.arjuna.")) {
                        throw new ClassNotFoundException(name);
                    }
                    return super.loadClass(name);
                }
            };
            ServletContext ctxWithoutNarayana = mock(ServletContext.class);
            when(ctxWithoutNarayana.getClassLoader()).thenReturn(withoutNarayanaCl);
            initializer.onStartup(Set.of(), ctxWithoutNarayana);

            // 3. Cobre configuração completa do Narayana JTA + registerTomcatJndiResources
            ServletContext ctxTomcat = createFakeTomcatServletContext(getClass().getClassLoader());
            initializer.onStartup(Set.of(), ctxTomcat);
        } finally {
            if (prevCatalinaHome != null) {
                System.setProperty("catalina.home", prevCatalinaHome);
            } else {
                System.clearProperty("catalina.home");
            }
        }
    }
}
