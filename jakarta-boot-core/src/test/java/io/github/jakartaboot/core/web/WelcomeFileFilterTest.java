package io.github.jakartaboot.core.web;

import io.github.jakartaboot.core.config.BootConfiguration;
import io.github.jakartaboot.core.config.BootConfigurationTestHelper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class WelcomeFileFilterTest {

    @Test
    void shouldForwardRootRequestToConfiguredWelcomeFile() throws Exception {
        Properties props = new Properties();
        props.setProperty("jakarta.faces.welcome-files", "produtos.xhtml");
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);

        WelcomeFileFilter filter = new WelcomeFileFilter(config);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        ServletContext ctx = mock(ServletContext.class);
        RequestDispatcher dispatcher = mock(RequestDispatcher.class);

        when(req.getMethod()).thenReturn("GET");
        when(req.getContextPath()).thenReturn("/meu-app");
        when(req.getRequestURI()).thenReturn("/meu-app/");
        when(req.getServletContext()).thenReturn(ctx);
        when(ctx.getResource("/produtos.xhtml")).thenReturn(URI.create("file:///webapp/produtos.xhtml").toURL());
        when(req.getRequestDispatcher("/produtos.xhtml")).thenReturn(dispatcher);

        filter.doFilter(req, resp, chain);

        verify(dispatcher).forward(req, resp);
        verify(chain, never()).doFilter(req, resp);
    }

    @Test
    void shouldFallbackToDefaultIndexXhtmlWhenPropertyIsNotConfigured() throws Exception {
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(new Properties());
        WelcomeFileFilter filter = new WelcomeFileFilter(config);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        ServletContext ctx = mock(ServletContext.class);
        RequestDispatcher dispatcher = mock(RequestDispatcher.class);

        when(req.getMethod()).thenReturn("HEAD");
        when(req.getContextPath()).thenReturn("");
        when(req.getRequestURI()).thenReturn("/");
        when(req.getServletContext()).thenReturn(ctx);
        when(ctx.getResource("/index.xhtml")).thenReturn(URI.create("file:///webapp/index.xhtml").toURL());
        when(req.getRequestDispatcher("/index.xhtml")).thenReturn(dispatcher);

        filter.doFilter(req, resp, chain);

        verify(dispatcher).forward(req, resp);
        verify(chain, never()).doFilter(req, resp);
    }

    @Test
    void shouldContinueChainWhenWelcomeFileDoesNotExistOrRequestIsNotRoot() throws Exception {
        Properties props = new Properties();
        props.setProperty("jakarta.faces.welcome-files", "inexistente.xhtml, home.xhtml");
        BootConfiguration config = BootConfigurationTestHelper.fromProperties(props);

        WelcomeFileFilter filter = new WelcomeFileFilter(config);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        ServletContext ctx = mock(ServletContext.class);

        // 1. Nenhum arquivo existe no contexto
        when(req.getMethod()).thenReturn("GET");
        when(req.getContextPath()).thenReturn("");
        when(req.getRequestURI()).thenReturn("/");
        when(req.getServletContext()).thenReturn(ctx);
        when(ctx.getClassLoader()).thenReturn(getClass().getClassLoader());
        when(ctx.getResource(anyString())).thenReturn(null);

        filter.doFilter(req, resp, chain);
        verify(chain, times(1)).doFilter(req, resp);

        // 2. Requisição para sub-rota (/api/produtos)
        when(req.getRequestURI()).thenReturn("/api/produtos");
        filter.doFilter(req, resp, chain);
        verify(chain, times(2)).doFilter(req, resp);

        // 3. Método POST na raiz não sofre forward
        when(req.getMethod()).thenReturn("POST");
        when(req.getRequestURI()).thenReturn("/");
        filter.doFilter(req, resp, chain);
        verify(chain, times(3)).doFilter(req, resp);

        assertThat(WelcomeFileFilter.parseWelcomeFiles(" , ")).containsExactly("index.xhtml");
    }

    @Test
    void shouldResolveWelcomeFileFromMetaInfResourcesAndHandleEdgeCases() throws Exception {
        WelcomeFileFilter defaultFilter = new WelcomeFileFilter();
        assertThat(WelcomeFileFilter.parseWelcomeFiles(null)).containsExactly("index.xhtml");
        assertThat(WelcomeFileFilter.parseWelcomeFiles("")).containsExactly("index.xhtml");

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        ServletContext ctx = mock(ServletContext.class);
        RequestDispatcher dispatcher = mock(RequestDispatcher.class);

        ClassLoader metaInfCl = new ClassLoader(getClass().getClassLoader()) {
            @Override
            public java.net.URL getResource(String name) {
                if ("META-INF/resources/index.xhtml".equals(name)) {
                    try {
                        return URI.create("file:///jar/META-INF/resources/index.xhtml").toURL();
                    } catch (Exception e) {
                        return null;
                    }
                }
                return super.getResource(name);
            }
        };

        when(req.getMethod()).thenReturn("GET");
        when(req.getContextPath()).thenReturn("");
        when(req.getRequestURI()).thenReturn("/");
        when(req.getServletContext()).thenReturn(ctx);
        when(ctx.getResource("/index.xhtml")).thenReturn(null);
        when(ctx.getClassLoader()).thenReturn(metaInfCl);
        when(req.getRequestDispatcher("/index.xhtml")).thenReturn(dispatcher);

        defaultFilter.doFilter(req, resp, chain);
        verify(dispatcher).forward(req, resp);
    }

}
