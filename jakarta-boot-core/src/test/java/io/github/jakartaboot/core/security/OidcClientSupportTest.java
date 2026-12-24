package io.github.jakartaboot.core.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class OidcClientSupportTest {

        @Test
        void shouldBuildAuthorizationUrlAndExtractRedirectPath() {
                JwtTokenValidator validator = new JwtTokenValidator("https://example.com", "my-client");
                OidcClientSupport support = new OidcClientSupport(
                                "https://example.com",
                                "my-client",
                                "my-secret",
                                "http://localhost:8080/app/callback",
                                validator);

                assertThat(support.isRedirectFlowEnabled()).isTrue();
                assertThat(support.getRedirectUriPath()).isEqualTo("/app/callback");

                String url = support.buildAuthorizationUrl("xyz-123");
                assertThat(url)
                                .startsWith("https://example.com/protocol/openid-connect/auth?")
                                .contains("client_id=my-client")
                                .contains("state=xyz-123");

        }

        @Test
        void shouldHandleDisabledOrInvalidRedirectUri() {
                JwtTokenValidator validator = new JwtTokenValidator("", "");
                OidcClientSupport disabled = new OidcClientSupport("", "", "", "", validator);
                assertThat(disabled.isRedirectFlowEnabled()).isFalse();
                assertThat(disabled.getRedirectUriPath()).isEmpty();

                OidcClientSupport invalidUri = new OidcClientSupport("https://example.com", "cid", "", "://invalid uri",
                                validator);
                assertThat(invalidUri.getRedirectUriPath()).isEqualTo("://invalid uri");
        }

        @Test
        @SuppressWarnings("unchecked")
        void shouldExchangeCodeForPrincipalOnValidResponse() throws Exception {
                String issuer = "https://example.com";
                String clientId = "my-client";
                JwtTokenValidator validator = new JwtTokenValidator(issuer, clientId);
                HttpClient httpClient = mock(HttpClient.class);
                HttpResponse<String> response = mock(HttpResponse.class);

                String jwt = createJwt(issuer, clientId, Instant.now().plusSeconds(600).getEpochSecond());
                when(response.statusCode()).thenReturn(200);
                when(response.body()).thenReturn("{\"id_token\":\"" + jwt + "\"}");
                when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

                OidcClientSupport support = new OidcClientSupport(
                                issuer, clientId, "secret", "http://localhost:8080/callback", validator, httpClient);

                Optional<JwtTokenValidator.JwtPrincipal> principal = support.exchangeCodeForPrincipal("valid-code");
                assertThat(principal).isPresent();
                assertThat(principal.get().subject()).isEqualTo("alice");
        }

        @Test
        @SuppressWarnings("unchecked")
        void shouldReturnEmptyOnFailedTokenExchangeOrBlankCode() throws Exception {
                JwtTokenValidator validator = new JwtTokenValidator("https://example.com", "my-client");
                HttpClient httpClient = mock(HttpClient.class);
                HttpResponse<String> errorResponse = mock(HttpResponse.class);

                when(errorResponse.statusCode()).thenReturn(400);
                when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                                .thenReturn(errorResponse);

                OidcClientSupport support = new OidcClientSupport(
                                "https://example.com", "my-client", "", "http://localhost:8080/callback", validator,
                                httpClient);

                assertThat(support.exchangeCodeForPrincipal("")).isEmpty();
                assertThat(support.exchangeCodeForPrincipal(null)).isEmpty();
                assertThat(support.exchangeCodeForPrincipal("bad-code")).isEmpty();

                when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                                .thenThrow(new IOException("network error"));
                assertThat(support.exchangeCodeForPrincipal("net-fail")).isEmpty();
        }

        private String createJwt(String iss, String aud, long exp) {
                String header = Base64.getUrlEncoder().withoutPadding()
                                .encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
                String payload = Base64.getUrlEncoder().withoutPadding()
                                .encodeToString(String
                                                .format("{\"iss\":\"%s\",\"aud\":\"%s\",\"sub\":\"alice\",\"exp\":%d}",
                                                                iss, aud, exp)
                                                .getBytes(StandardCharsets.UTF_8));
                return header + "." + payload + ".";
        }
}
