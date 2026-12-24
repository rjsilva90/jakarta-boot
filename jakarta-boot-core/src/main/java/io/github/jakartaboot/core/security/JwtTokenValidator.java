package io.github.jakartaboot.core.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class JwtTokenValidator {

    public record JwtPrincipal(String subject, Set<String> roles) {}

    private static final Pattern STRING_CLAIM = Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern NUMBER_CLAIM = Pattern.compile("\"([^\"]+)\"\\s*:\\s*(\\d+)");
    private static final Pattern ROLES_ARRAY = Pattern.compile("\"roles\"\\s*:\\s*\\[([^\\]]*)\\]");

    private final String expectedIssuer;
    private final String expectedClientId;

    public JwtTokenValidator(String expectedIssuer, String expectedClientId) {
        this.expectedIssuer = expectedIssuer;
        this.expectedClientId = expectedClientId;
    }

    public Optional<JwtPrincipal> validate(String bearerToken) {
        if (bearerToken == null || bearerToken.isBlank()) {
            return Optional.empty();
        }
        String[] parts = bearerToken.split("\\.");
        if (parts.length < 2) {
            return Optional.empty();
        }

        try {
            byte[] decodedBytes = Base64.getUrlDecoder().decode(parts[1]);
            String payloadJson = new String(decodedBytes, StandardCharsets.UTF_8);

            Map<String, String> stringClaims = extractStringClaims(payloadJson);
            Map<String, Long> numberClaims = extractNumberClaims(payloadJson);

            // 1. Valida Issuer (iss)
            String iss = stringClaims.get("iss");
            if (expectedIssuer != null && !expectedIssuer.isBlank() && !expectedIssuer.equals(iss)) {
                return Optional.empty();
            }

            // 2. Valida Client ID (aud ou azp) se configurado
            if (expectedClientId != null && !expectedClientId.isBlank()) {
                String aud = stringClaims.get("aud");
                String azp = stringClaims.get("azp");
                if (!expectedClientId.equals(aud) && !expectedClientId.equals(azp)) {
                    return Optional.empty();
                }
            }

            // 3. Valida Expiração (exp)
            Long exp = numberClaims.get("exp");
            if (exp != null && Instant.now().getEpochSecond() >= exp) {
                return Optional.empty();
            }

            String subject = stringClaims.getOrDefault("sub", "anonymous");
            Set<String> roles = extractRoles(payloadJson);
            return Optional.of(new JwtPrincipal(subject, roles));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private Map<String, String> extractStringClaims(String json) {
        Map<String, String> map = new HashMap<>();
        Matcher m = STRING_CLAIM.matcher(json);
        while (m.find()) {
            map.put(m.group(1), m.group(2));
        }
        return map;
    }

    private Map<String, Long> extractNumberClaims(String json) {
        Map<String, Long> map = new HashMap<>();
        Matcher m = NUMBER_CLAIM.matcher(json);
        while (m.find()) {
            map.put(m.group(1), Long.parseLong(m.group(2)));
        }
        return map;
    }

    private Set<String> extractRoles(String json) {
        Matcher m = ROLES_ARRAY.matcher(json);
        if (!m.find()) {
            return Set.of();
        }
        String rawList = m.group(1);
        Set<String> roles = new LinkedHashSet<>();
        for (String item : rawList.split(",")) {
            String cleaned = item.trim().replace("\"", "");
            if (!cleaned.isEmpty()) {
                roles.add(cleaned);
            }
        }
        return Set.copyOf(roles);
    }
}
