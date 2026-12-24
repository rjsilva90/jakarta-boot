package io.github.jakartaboot.core.web;

import jakarta.servlet.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Garante codificação UTF-8 em todas as requisições e respostas HTTP (RF11).
 */
public class Utf8CharacterEncodingFilter implements Filter {

    private static final String UTF_8 = StandardCharsets.UTF_8.name();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (request.getCharacterEncoding() == null) {
            request.setCharacterEncoding(UTF_8);
        }
        response.setCharacterEncoding(UTF_8);
        chain.doFilter(request, response);
    }
}
