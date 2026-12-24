package io.github.jakartaboot.core.security;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Suporte leve ao fluxo Authorization Code OIDC para aplicações Jakarta Faces (RF08),
 * utilizando exclusivamente APIs nativas do Java 21.
 */
public class OidcClientSupport {

    private static final Pattern ID_TOKEN_PATTERN = Pattern.compile("\"id_token\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ACCESS_TOKEN_PATTERN = Pattern.compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"");

    private final String issuerUri;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final JwtTokenValidator tokenValidator;
    private final HttpClient httpClient;

    public OidcClientSupport(
            String issuerUri,
            String clientId,
            String clientSecret,
            String redirectUri,
            JwtTokenValidator tokenValidator
    ) {
        this(
                issuerUri,
                clientId,
                clientSecret,
                redirectUri,
                tokenValidator,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
        );
    }

    OidcClientSupport(
            String issuerUri,
            String clientId,
            String clientSecret,
            String redirectUri,
            JwtTokenValidator tokenValidator,
            HttpClient httpClient
    ) {
        this.issuerUri = trimTrailingSlash(issuerUri);
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.tokenValidator = tokenValidator;
        this.httpClient = httpClient;
    }

    public boolean isRedirectFlowEnabled() {
        return !issuerUri.isBlank() && !clientId.isBlank() && !redirectUri.isBlank();
    }

    public String getRedirectUriPath() {
        if (redirectUri.isBlank()) {
            return "";
        }
        try {
            return URI.create(redirectUri).getPath();
        } catch (IllegalArgumentException e) {
            return redirectUri;
        }
    }

    public String buildAuthorizationUrl(String state) {
        return issuerUri + "/protocol/openid-connect/auth"
                + "?response_type=code"
                + "&scope=" + encode("openid profile email")
                + "&client_id=" + encode(clientId)
                + "&redirect_uri=" + encode(redirectUri)
                + "&state=" + encode(state);
    }

    public Optional<JwtTokenValidator.JwtPrincipal> exchangeCodeForPrincipal(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }

        String formBody = "grant_type=authorization_code"
                + "&code=" + encode(code)
                + "&redirect_uri=" + encode(redirectUri)
                + "&client_id=" + encode(clientId)
                + (clientSecret != null && !clientSecret.isBlank() ? "&client_secret=" + encode(clientSecret) : "");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(issuerUri + "/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(formBody))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return Optional.empty();
            }
            return extractTokenFromResponse(response.body()).flatMap(tokenValidator::validate);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return Optional.empty();
        }
    }

    private Optional<String> extractTokenFromResponse(String json) {
        Matcher idMatcher = ID_TOKEN_PATTERN.matcher(json);
        if (idMatcher.find()) {
            return Optional.of(idMatcher.group(1));
        }
        Matcher accessMatcher = ACCESS_TOKEN_PATTERN.matcher(json);
        if (accessMatcher.find()) {
            return Optional.of(accessMatcher.group(1));
        }
        return Optional.empty();
    }

    private static String trimTrailingSlash(String uri) {
        if (uri == null) {
            return "";
        }
        return uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
