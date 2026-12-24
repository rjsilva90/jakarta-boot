package io.github.jakartaboot.core.security;

import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Aplica guardrails de segurança Fail-Fast na inicialização da aplicação (RF04, RF08, RF10, RNF05).
 */
public final class SecurityGuardrailsValidator {

    private static final Set<String> DESTRUCTIVE_DDL_MODES = Set.of(
            "create",
            "create-drop",
            "drop",
            "drop-and-create"
    );

    private SecurityGuardrailsValidator() {
    }

    public static void validate(BootConfiguration config, List<String> securedClasses) {
        validateOAuth2FailClosed(config, securedClasses);
        if (config.isProductionProfile()) {
            validateProductionJpaDdl(config);
            validateProductionFacesSettings(config);
        }
    }

    static void validateOAuth2FailClosed(BootConfiguration config, List<String> securedClasses) {
        if (securedClasses == null || securedClasses.isEmpty()) {
            return;
        }
        boolean failOnUnconfigured = config.getBoolean("jakarta.security.fail-on-unconfigured-roles", true);
        if (!failOnUnconfigured) {
            return;
        }
        String issuerUri = config.getString("jakarta.security.oauth2.issuer-uri", "");
        if (issuerUri.isBlank()) {
            throw new JakartaBootException(
                    "Segurança Fail-Closed (RNF05): Classes protegidas com @RolesAllowed/@DeclareRoles detectadas "
                            + securedClasses + ", mas 'jakarta.security.oauth2.issuer-uri' não está configurado."
            );
        }
    }

    static void validateProductionJpaDdl(BootConfiguration config) {
        boolean allowDestructive = config.getBoolean("jakarta.jpa.allow-destructive-ddl-in-prod", false);
        if (allowDestructive) {
            return;
        }
        String ddlAuto = config.getString("jakarta.jpa.ddl-auto", "none").trim().toLowerCase(Locale.ROOT);
        if (DESTRUCTIVE_DDL_MODES.contains(ddlAuto)) {
            throw new JakartaBootException(
                    "Guardrail de Produção (RF04/RNF05): 'jakarta.jpa.ddl-auto=" + ddlAuto
                            + "' não é permitido com perfil 'prod' ativo."
            );
        }
    }

    static void validateProductionFacesSettings(BootConfiguration config) {
        String projectStage = config.getString("jakarta.faces.project-stage", "Production").trim();
        if ("Development".equalsIgnoreCase(projectStage)) {
            throw new JakartaBootException(
                    "Guardrail de Produção (RF10/RNF05): 'jakarta.faces.project-stage=Development' "
                            + "não é permitido com perfil 'prod' ativo."
            );
        }

        String stateSaving = config.getString("jakarta.faces.state-saving-method", "server").trim();
        if ("client".equalsIgnoreCase(stateSaving)) {
            String encryptionKey = config.getString("jakarta.faces.state-encryption-key", "");
            if (encryptionKey.isBlank()) {
                throw new JakartaBootException(
                        "Guardrail de Produção (RF10/RNF05): 'jakarta.faces.state-saving-method=client' exige "
                                + "'jakarta.faces.state-encryption-key' configurada em perfil 'prod'."
                );
            }
        }
    }
}
