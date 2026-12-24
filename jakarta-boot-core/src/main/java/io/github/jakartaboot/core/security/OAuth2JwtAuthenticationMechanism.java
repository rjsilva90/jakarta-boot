package io.github.jakartaboot.core.security;

import io.github.jakartaboot.core.config.BootConfiguration;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.AuthenticationStatus;
import jakarta.security.enterprise.authentication.mechanism.http.HttpAuthenticationMechanism;
import jakarta.security.enterprise.authentication.mechanism.http.HttpMessageContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class OAuth2JwtAuthenticationMechanism implements HttpAuthenticationMechanism {

    static final String SESSION_PRINCIPAL_KEY = "jakarta.boot.security.oidc.principal";
    static final String SESSION_STATE_KEY = "jakarta.boot.security.oidc.state";
    static final String SESSION_TARGET_URI_KEY = "jakarta.boot.security.oidc.target_uri";

    private final boolean enabled;
    private final JwtTokenValidator validator;
    private final OidcClientSupport oidcClient;

    @Inject
    public OAuth2JwtAuthenticationMechanism(BootConfiguration config) {
        String issuerUri = config.getString("jakarta.security.oauth2.issuer-uri", "");
        String clientId = config.getString("jakarta.security.oauth2.client-id", "");
        String clientSecret = config.getString("jakarta.security.oauth2.client-secret", "");
        String redirectUri = config.getString("jakarta.security.oauth2.redirect-uri", "");

        this.enabled = !issuerUri.isBlank();
        this.validator = new JwtTokenValidator(issuerUri, clientId);
        this.oidcClient = new OidcClientSupport(issuerUri, clientId, clientSecret, redirectUri, this.validator);
    }

    // Construtor package-private para testes unitários
    OAuth2JwtAuthenticationMechanism(boolean enabled, JwtTokenValidator validator, OidcClientSupport oidcClient) {
        this.enabled = enabled;
        this.validator = validator;
        this.oidcClient = oidcClient;
    }

    @Override
    public AuthenticationStatus validateRequest(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpMessageContext context
    ) {
        if (!enabled) {
            return context.doNothing();
        }

        // 1. Fluxo Bearer Token (APIs REST / JAX-RS)
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring("Bearer ".length()).trim();
            Optional<JwtTokenValidator.JwtPrincipal> principalOpt = validator.validate(token);
            if (principalOpt.isEmpty()) {
                return context.responseUnauthorized();
            }
            var principal = principalOpt.get();
            return context.notifyContainerAboutLogin(principal.subject(), principal.roles());
        }

        // 2. Fluxo Web / Jakarta Faces com OIDC Redirect (quando redirect-uri está configurado)
        if (oidcClient.isRedirectFlowEnabled() && isBrowserOrFacesRequest(request)) {
            return handleOidcRedirectFlow(request, response, context);
        }

        // 3. Fallback padrão para recursos protegidos sem credenciais
        if (context.isProtected()) {
            return context.responseUnauthorized();
        }
        return context.doNothing();
    }

    private AuthenticationStatus handleOidcRedirectFlow(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpMessageContext context
    ) {
        HttpSession session = request.getSession(false);

        // 2a. Usuário já autenticado na sessão HTTP
        if (session != null && session.getAttribute(SESSION_PRINCIPAL_KEY) instanceof JwtTokenValidator.JwtPrincipal cached) {
            return context.notifyContainerAboutLogin(cached.subject(), cached.roles());
        }

        // 2b. Callback do provedor OIDC (?code=...&state=...)
        String code = request.getParameter("code");
        String state = request.getParameter("state");
        if (code != null && !code.isBlank() && isCallbackRequest(request)) {
            if (session == null || state == null || !state.equals(session.getAttribute(SESSION_STATE_KEY))) {
                return context.responseUnauthorized();
            }
            Optional<JwtTokenValidator.JwtPrincipal> exchanged = oidcClient.exchangeCodeForPrincipal(code);
            if (exchanged.isEmpty()) {
                return context.responseUnauthorized();
            }

            JwtTokenValidator.JwtPrincipal principal = exchanged.get();
            session.removeAttribute(SESSION_STATE_KEY);
            session.setAttribute(SESSION_PRINCIPAL_KEY, principal);

            String targetUri = (String) session.getAttribute(SESSION_TARGET_URI_KEY);
            session.removeAttribute(SESSION_TARGET_URI_KEY);
            context.notifyContainerAboutLogin(principal.subject(), principal.roles());

            if (targetUri != null && !targetUri.isBlank()) {
                return context.redirect(targetUri);
            }
            return AuthenticationStatus.SUCCESS;
        }

        // 2c. Recurso protegido sem sessão ativa -> redireciona para o provedor OIDC
        if (context.isProtected()) {
            HttpSession newSession = request.getSession(true);
            String generatedState = UUID.randomUUID().toString();
            newSession.setAttribute(SESSION_STATE_KEY, generatedState);
            newSession.setAttribute(SESSION_TARGET_URI_KEY, buildFullRequestUrl(request));
            return context.redirect(oidcClient.buildAuthorizationUrl(generatedState));
        }

        return context.doNothing();
    }

    private boolean isBrowserOrFacesRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri != null && (uri.endsWith(".xhtml") || isCallbackRequest(request))) {
            return true;
        }
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("text/html");
    }

    private boolean isCallbackRequest(HttpServletRequest request) {
        String callbackPath = oidcClient.getRedirectUriPath();
        String requestUri = request.getRequestURI();
        return !callbackPath.isBlank() && requestUri != null && requestUri.endsWith(callbackPath);
    }

    private String buildFullRequestUrl(HttpServletRequest request) {
        StringBuffer url = request.getRequestURL();
        String query = request.getQueryString();
        if (query != null && !query.isBlank()) {
            url.append('?').append(query);
        }
        return url.toString();
    }
}
