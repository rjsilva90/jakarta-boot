package io.github.jakartaboot.core.jpa;

import io.github.jakartaboot.api.DataSourceConfig;
import io.github.jakartaboot.api.JakartaBootException;
import io.github.jakartaboot.core.config.BootConfiguration;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class JpaPropertiesMapper {

    private JpaPropertiesMapper() {
    }

    public static Map<String, Object> mapJpaProperties(DataSourceConfig dsConfig, BootConfiguration bootConfig) {
        Map<String, Object> props = new LinkedHashMap<>();

        String prefix = dsConfig.isDefault() ? "jakarta.jpa." : "jakarta.jpa." + dsConfig.name() + ".";
        String ddlAuto = bootConfig.getString(prefix + "ddl-auto",
                bootConfig.getString("jakarta.jpa.ddl-auto", "none")).toLowerCase(Locale.ROOT);

        String schemaAction = switch (ddlAuto) {
            case "none" -> "none";
            case "create" -> "create";
            case "create-drop" -> "drop-and-create";
            case "drop" -> "drop";
            case "update" -> "create"; // Fallback padrão JPA 3.2
            case "validate" -> "none";
            default -> throw new JakartaBootException(
                    "Valor inválido para 'jakarta.jpa.ddl-auto': '" + ddlAuto + "'. " +
                            "Valores aceitos: none, create, create-drop, drop, update, validate.");
        };

        props.put("jakarta.persistence.schema-generation.database.action", schemaAction);
        props.put("jakarta.persistence.jdbc.driver", dsConfig.driverClassName());
        props.put("jakarta.persistence.jdbc.url", dsConfig.url());
        props.put("jakarta.persistence.jdbc.user", dsConfig.username());
        props.put("jakarta.persistence.jdbc.password", dsConfig.password());

        // Propriedades de compatibilidade para provedores (Hibernate / EclipseLink)
        if ("update".equals(ddlAuto) || "validate".equals(ddlAuto)) {
            props.put("hibernate.hbm2ddl.auto", ddlAuto);
        }
        props.put("hibernate.dialect", dsConfig.dialect());

        // Propriedades de compatibilidade para EclipseLink 5.0 (GlassFish / Payara /
        // Liberty)
        props.put("eclipselink.weaving", "false");

        String url = dsConfig.url().toLowerCase(Locale.ROOT);
        if (url.startsWith("jdbc:h2:")) {
            props.put("eclipselink.target-database", "org.eclipse.persistence.platform.database.H2Platform");
        } else if (url.startsWith("jdbc:postgresql:")) {
            props.put("eclipselink.target-database", "org.eclipse.persistence.platform.database.PostgreSQLPlatform");
        } else if (url.startsWith("jdbc:mysql:") || url.startsWith("jdbc:mariadb:")) {
            props.put("eclipselink.target-database", "org.eclipse.persistence.platform.database.MySQLPlatform");
        } else if (url.startsWith("jdbc:oracle:")) {
            props.put("eclipselink.target-database", "org.eclipse.persistence.platform.database.OraclePlatform");
        } else if (url.startsWith("jdbc:sqlserver:")) {
            props.put("eclipselink.target-database", "org.eclipse.persistence.platform.database.SQLServerPlatform");
        }

        if ("create".equals(ddlAuto) || "create-drop".equals(ddlAuto) || "update".equals(ddlAuto)) {
            props.put("eclipselink.ddl-generation", "create-or-extend-tables");
            props.put("eclipselink.ddl-generation.output-mode", "database");
        }

        boolean showSql = bootConfig.getBoolean(prefix + "show-sql",
                bootConfig.getBoolean("jakarta.jpa.show-sql", false));
        if (showSql) {
            props.put("hibernate.show_sql", "true");
            props.put("hibernate.format_sql", "true");
            props.put("eclipselink.logging.level.sql", "FINE");
        }

        return Map.copyOf(props);
    }

}
