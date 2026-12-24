package io.github.jakartaboot.core.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class Utf8CharacterEncodingFilterTest {

    @Test
    void shouldEnforceUtf8OnRequestAndResponse() throws Exception {
        Utf8CharacterEncodingFilter filter = new Utf8CharacterEncodingFilter();
        ServletRequest req = mock(ServletRequest.class);
        ServletResponse res = mock(ServletResponse.class);
        FilterChain chain = mock(FilterChain.class);

        when(req.getCharacterEncoding()).thenReturn(null);

        filter.doFilter(req, res, chain);

        verify(req).setCharacterEncoding("UTF-8");
        verify(res).setCharacterEncoding("UTF-8");
        verify(chain).doFilter(req, res);
    }
}
