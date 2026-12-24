package io.github.jakartaboot.core.rest;

import io.github.jakartaboot.core.config.BootConfiguration;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Interceptador global de exceções Jakarta REST que padroniza respostas de erro
 * no formato RFC 9457 ({@code application/problem+json}) (RF12).
 */
@Provider
@ApplicationScoped
public class ProblemDetailsExceptionMapper implements ExceptionMapper<Throwable> {

    private final boolean enabled;
    private final boolean includeDetails;
    private final String baseTypeUri;

    @Context
    UriInfo uriInfo;

    public ProblemDetailsExceptionMapper() {
        this(new BootConfiguration());
    }

    @Inject
    public ProblemDetailsExceptionMapper(BootConfiguration config) {
        this.enabled = config.getBoolean("jakarta.rest.problem-details.enabled", true);
        boolean isProd = isProductionProfile(config);
        this.includeDetails = config.getBoolean("jakarta.rest.problem-details.include-exception-details", !isProd);
        this.baseTypeUri = normalizeBaseUri(config.getString("jakarta.rest.problem-details.base-type-uri", "about:blank"));
    }

    @Override
    public Response toResponse(Throwable exception) {
        if (!enabled) {
            if (exception instanceof WebApplicationException wae && wae.getResponse() != null) {
                return wae.getResponse();
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).build();
        }

        String instance = resolveInstancePath();

        // 1. Erros de validação Jakarta Bean Validation (@Valid)
        if (exception instanceof ConstraintViolationException cve) {
            List<ProblemDetail.FieldViolation> violations = cve.getConstraintViolations().stream()
                    .map(v -> new ProblemDetail.FieldViolation(extractFieldName(v), v.getMessage()))
                    .sorted(Comparator.comparing(ProblemDetail.FieldViolation::field))
                    .toList();

            ProblemDetail problem = new ProblemDetail(
                    resolveType("validation-error"),
                    "Validation Failed",
                    Response.Status.BAD_REQUEST.getStatusCode(),
                    "One or more fields failed validation.",
                    instance,
                    Instant.now(),
                    violations
            );
            return buildProblemResponse(problem);
        }

        // 2. Exceções HTTP explícitas do Jakarta REST (404, 401, 403, etc.)
        if (exception instanceof WebApplicationException wae) {
            int status = wae.getResponse() != null
                    ? wae.getResponse().getStatus()
                    : Response.Status.INTERNAL_SERVER_ERROR.getStatusCode();
            Response.Status statusEnum = Response.Status.fromStatusCode(status);
            String title = statusEnum != null ? statusEnum.getReasonPhrase() : "HTTP Error";
            String detail = includeDetails && wae.getMessage() != null ? wae.getMessage() : title;

            ProblemDetail problem = new ProblemDetail(
                    resolveType("http-" + status),
                    title,
                    status,
                    detail,
                    instance,
                    Instant.now(),
                    List.of()
            );
            return buildProblemResponse(problem);
        }

        // 3. Falhas inesperadas (HTTP 500)
        String detail = includeDetails && exception.getMessage() != null
                ? exception.getMessage()
                : "An unexpected internal error occurred.";

        ProblemDetail problem = new ProblemDetail(
                resolveType("internal-error"),
                "Internal Server Error",
                Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(),
                detail,
                instance,
                Instant.now(),
                List.of()
        );
        return buildProblemResponse(problem);
    }

    private Response buildProblemResponse(ProblemDetail problem) {
        return Response.status(problem.status())
                .type(ProblemDetail.MEDIA_TYPE)
                .entity(problem.toJson())
                .build();
    }

    private String resolveInstancePath() {
        if (uriInfo != null && uriInfo.getRequestUri() != null) {
            return uriInfo.getRequestUri().getPath();
        }
        return null;
    }

    private String resolveType(String slug) {
        if ("about:blank".equals(baseTypeUri)) {
            return "about:blank";
        }
        return baseTypeUri + "/" + slug;
    }

    private static String extractFieldName(ConstraintViolation<?> violation) {
        String leaf = "";
        for (Path.Node node : violation.getPropertyPath()) {
            if (node.getName() != null) {
                leaf = node.getName();
            }
        }
        return leaf.isEmpty() ? violation.getPropertyPath().toString() : leaf;
    }

    private static boolean isProductionProfile(BootConfiguration config) {
        String profiles = config.getString("jakarta.profiles.active", "");
        return Set.of(profiles.split(",")).stream()
                .map(String::trim)
                .anyMatch(p -> "prod".equalsIgnoreCase(p) || "production".equalsIgnoreCase(p));
    }

    private static String normalizeBaseUri(String uri) {
        if (uri == null || uri.isBlank() || "about:blank".equalsIgnoreCase(uri.trim())) {
            return "about:blank";
        }
        String trimmed = uri.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
