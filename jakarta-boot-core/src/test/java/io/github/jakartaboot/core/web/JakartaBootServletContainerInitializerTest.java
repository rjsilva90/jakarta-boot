package io.github.jakartaboot.core.web;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletRegistration;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyString;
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

        BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);
        JakartaBootServletContainerInitializer initializer = new JakartaBootServletContainerInitializer(config) {
            @Override
            boolean isFacesPresentOnClasspath(ClassLoader cl) {
                return true;
            }
        };

        ServletContext ctx = mock(ServletContext.class);
        ServletRegistration.Dynamic registration = mock(ServletRegistration.Dynamic.class);
        when(ctx.getClassLoader()).thenReturn(getClass().getClassLoader());
        when(ctx.getResourcePaths("/")).thenReturn(Set.of("/index.xhtml", "/WEB-INF/"));
        when(ctx.getServletRegistrations()).thenReturn(Map.of());
        when(ctx.addServlet("FacesServlet", "jakarta.faces.webapp.FacesServlet")).thenReturn(registration);

        initializer.onStartup(Set.of(), ctx);

        verify(ctx).setInitParameter("jakarta.faces.PROJECT_STAGE", "Development");
        verify(ctx).addServlet("FacesServlet", "jakarta.faces.webapp.FacesServlet");
        verify(registration).setLoadOnStartup(1);
        verify(registration).addMapping("*.xhtml");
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

}
