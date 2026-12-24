package io.github.jakartaboot.core.security;

import jakarta.security.enterprise.AuthenticationStatus;
import jakarta.security.enterprise.authentication.mechanism.http.HttpMessageContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.*;

class OAuth2JwtAuthenticationMechanismTest {

    @Test
    void shouldAuthenticateValidBearerTokenForRestRequests() {
        String issuer = "https://example.com";
        String clientId = "jakarta-app";
        JwtTokenValidator validator = new JwtTokenValidator(issuer, clientId);
        OidcClientSupport oidcClient = new OidcClientSupport(issuer, clientId, "", "", validator);
        OAuth2JwtAuthenticationMechanism mechanism = new OAuth2JwtAuthenticationMechanism(true, validator, oidcClient);

        String token = createUnsignedJwt(issuer, clientId, Instant.now().plusSeconds(3600).getEpochSecond());
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        HttpMessageContext ctx = mock(HttpMessageContext.class);

        when(req.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(ctx.notifyContainerAboutLogin("user-123", Set.of("ADMIN"))).thenReturn(AuthenticationStatus.SUCCESS);

        AuthenticationStatus status = mechanism.validateRequest(req, res, ctx);

        assertThat(status).isEqualTo(AuthenticationStatus.SUCCESS);
    }

    @Test
    void shouldRedirectProtectedFacesViewToOidcProvider() {
        String issuer = "https://example.com";
        String clientId = "jakarta-app";
        String redirectUri = "https://example.com";
        JwtTokenValidator validator = new JwtTokenValidator(issuer, clientId);
        OidcClientSupport oidcClient = new OidcClientSupport(issuer, clientId, "secret", redirectUri, validator);
        OAuth2JwtAuthenticationMechanism mechanism = new OAuth2JwtAuthenticationMechanism(true, validator, oidcClient);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        HttpMessageContext ctx = mock(HttpMessageContext.class);
        HttpSession session = mock(HttpSession.class);

        when(req.getRequestURI()).thenReturn("/admin/dashboard.xhtml");
        when(req.getRequestURL()).thenReturn(new StringBuffer("https://example.com"));
        when(req.getSession(false)).thenReturn(null);
        when(req.getSession(true)).thenReturn(session);
        when(ctx.isProtected()).thenReturn(true);
        when(ctx.redirect(startsWith("https://example.com")))
                .thenReturn(AuthenticationStatus.SEND_CONTINUE);

        AuthenticationStatus status = mechanism.validateRequest(req, res, ctx);

        assertThat(status).isEqualTo(AuthenticationStatus.SEND_CONTINUE);
        verify(session).setAttribute(eq(OAuth2JwtAuthenticationMechanism.SESSION_STATE_KEY), anyString());
    }

    @Test
    void shouldCompleteOidcCallbackAndStorePrincipalInSession() {
        JwtTokenValidator validator = new JwtTokenValidator("https://example.com", "jakarta-app");
        OidcClientSupport oidcClient = mock(OidcClientSupport.class);
        when(oidcClient.isRedirectFlowEnabled()).thenReturn(true);
        when(oidcClient.getRedirectUriPath()).thenReturn("/callback");
        when(oidcClient.exchangeCodeForPrincipal("auth-code-1"))
                .thenReturn(Optional.of(new JwtTokenValidator.JwtPrincipal("maria", Set.of("USER"))));

        OAuth2JwtAuthenticationMechanism mechanism = new OAuth2JwtAuthenticationMechanism(true, validator, oidcClient);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        HttpMessageContext ctx = mock(HttpMessageContext.class);
        HttpSession session = mock(HttpSession.class);

        when(req.getRequestURI()).thenReturn("/callback");
        when(req.getParameter("code")).thenReturn("auth-code-1");
        when(req.getParameter("state")).thenReturn("state-xyz");
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(OAuth2JwtAuthenticationMechanism.SESSION_STATE_KEY)).thenReturn("state-xyz");
        when(session.getAttribute(OAuth2JwtAuthenticationMechanism.SESSION_TARGET_URI_KEY))
                .thenReturn("https://example.com");
        when(ctx.redirect("https://example.com"))
                .thenReturn(AuthenticationStatus.SEND_CONTINUE);

        AuthenticationStatus status = mechanism.validateRequest(req, res, ctx);

        assertThat(status).isEqualTo(AuthenticationStatus.SEND_CONTINUE);
        verify(session).setAttribute(
                eq(OAuth2JwtAuthenticationMechanism.SESSION_PRINCIPAL_KEY),
                eq(new JwtTokenValidator.JwtPrincipal("maria", Set.of("USER")))
        );
        verify(ctx).notifyContainerAboutLogin("maria", Set.of("USER"));
    }

    private String createUnsignedJwt(String iss, String aud, long exp) {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String json = String.format(
                "{\"iss\":\"%s\",\"aud\":\"%s\",\"sub\":\"user-123\",\"exp\":%d,\"roles\":[\"ADMIN\"]}",
                iss, aud, exp
        );
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return header + "." + payload + ".";
    }

        @Test
    void shouldDoNothingWhenMechanismIsDisabled() {
        JwtTokenValidator validator = new JwtTokenValidator("", "");
        OidcClientSupport oidcClient = new OidcClientSupport("", "", "", "", validator);
        OAuth2JwtAuthenticationMechanism mechanism = new OAuth2JwtAuthenticationMechanism(false, validator, oidcClient);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        HttpMessageContext ctx = mock(HttpMessageContext.class);
        when(ctx.doNothing()).thenReturn(AuthenticationStatus.NOT_DONE);

        assertThat(mechanism.validateRequest(req, res, ctx)).isEqualTo(AuthenticationStatus.NOT_DONE);
    }

    @Test
    void shouldRejectInvalidBearerTokenAndProtectUnauthenticatedApiRequests() {
        String issuer = "https://example.com";
        String clientId = "jakarta-app";
        JwtTokenValidator validator = new JwtTokenValidator(issuer, clientId);
        OidcClientSupport oidcClient = new OidcClientSupport(issuer, clientId, "", "", validator);
        OAuth2JwtAuthenticationMechanism mechanism = new OAuth2JwtAuthenticationMechanism(true, validator, oidcClient);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        HttpMessageContext ctx = mock(HttpMessageContext.class);
        when(ctx.responseUnauthorized()).thenReturn(AuthenticationStatus.SEND_FAILURE);

        // Bearer inválido
        when(req.getHeader("Authorization")).thenReturn("Bearer token-invalido");
        assertThat(mechanism.validateRequest(req, res, ctx)).isEqualTo(AuthenticationStatus.SEND_FAILURE);

        // Sem header Authorization em endpoint protegido
        when(req.getHeader("Authorization")).thenReturn(null);
        when(ctx.isProtected()).thenReturn(true);
        assertThat(mechanism.validateRequest(req, res, ctx)).isEqualTo(AuthenticationStatus.SEND_FAILURE);
    }

    @Test
    void shouldReuseCachedPrincipalFromHttpSession() {
        JwtTokenValidator validator = new JwtTokenValidator("https://example.com", "jakarta-app");
        OidcClientSupport oidcClient = new OidcClientSupport(
                "https://example.com", "jakarta-app", "secret", "https://example.com", validator
        );
        OAuth2JwtAuthenticationMechanism mechanism = new OAuth2JwtAuthenticationMechanism(true, validator, oidcClient);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        HttpMessageContext ctx = mock(HttpMessageContext.class);
        HttpSession session = mock(HttpSession.class);

        when(req.getRequestURI()).thenReturn("/perfil.xhtml");
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(OAuth2JwtAuthenticationMechanism.SESSION_PRINCIPAL_KEY))
                .thenReturn(new JwtTokenValidator.JwtPrincipal("joao", Set.of("USER")));
        when(ctx.notifyContainerAboutLogin("joao", Set.of("USER"))).thenReturn(AuthenticationStatus.SUCCESS);

        assertThat(mechanism.validateRequest(req, res, ctx)).isEqualTo(AuthenticationStatus.SUCCESS);
    }

    @Test
    void shouldRejectOidcCallbackWithInvalidStateOrFailedExchange() {
        JwtTokenValidator validator = new JwtTokenValidator("https://example.com", "jakarta-app");
        OidcClientSupport oidcClient = mock(OidcClientSupport.class);
        when(oidcClient.isRedirectFlowEnabled()).thenReturn(true);
        when(oidcClient.getRedirectUriPath()).thenReturn("/callback");

        OAuth2JwtAuthenticationMechanism mechanism = new OAuth2JwtAuthenticationMechanism(true, validator, oidcClient);

        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        HttpMessageContext ctx = mock(HttpMessageContext.class);
        HttpSession session = mock(HttpSession.class);

        when(req.getRequestURI()).thenReturn("/callback");
        when(req.getParameter("code")).thenReturn("code-123");
        when(req.getParameter("state")).thenReturn("state-errado");
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(OAuth2JwtAuthenticationMechanism.SESSION_STATE_KEY)).thenReturn("state-correto");
        when(ctx.responseUnauthorized()).thenReturn(AuthenticationStatus.SEND_FAILURE);

        assertThat(mechanism.validateRequest(req, res, ctx)).isEqualTo(AuthenticationStatus.SEND_FAILURE);

        // State válido mas falha na troca do code
        when(req.getParameter("state")).thenReturn("state-correto");
        when(oidcClient.exchangeCodeForPrincipal("code-123")).thenReturn(Optional.empty());
        assertThat(mechanism.validateRequest(req, res, ctx)).isEqualTo(AuthenticationStatus.SEND_FAILURE);
    }

}
