package io.github.jakartaboot.core.jdbc;

import io.github.jakartaboot.api.JakartaBootException;

import java.util.Locale;

public final class JdbcDriverInference {

    public record DatabaseMetadata(String driverClassName, String dialect) {}

    private JdbcDriverInference() {}

    public static DatabaseMetadata inferFromUrl(String jdbcUrl) {
        if (jdbcUrl == null || jdbcUrl.isBlank()) {
            throw new JakartaBootException("A propriedade 'jakarta.datasource.url' não pode ser nula ou vazia.");
        }

        String normalized = jdbcUrl.trim().toLowerCase(Locale.ROOT);
        if (!normalized.startsWith("jdbc:")) {
            throw new JakartaBootException("URL JDBC inválida (deve iniciar com 'jdbc:'): " + jdbcUrl);
        }

        if (normalized.startsWith("jdbc:postgresql:")) {
            return new DatabaseMetadata("org.postgresql.Driver", "org.hibernate.dialect.PostgreSQLDialect");
        }
        if (normalized.startsWith("jdbc:mysql:")) {
            return new DatabaseMetadata("com.mysql.cj.jdbc.Driver", "org.hibernate.dialect.MySQLDialect");
        }
        if (normalized.startsWith("jdbc:mariadb:")) {
            return new DatabaseMetadata("org.mariadb.jdbc.Driver", "org.hibernate.dialect.MariaDBDialect");
        }
        if (normalized.startsWith("jdbc:oracle:")) {
            return new DatabaseMetadata("oracle.jdbc.OracleDriver", "org.hibernate.dialect.OracleDialect");
        }
        if (normalized.startsWith("jdbc:sqlserver:")) {
            return new DatabaseMetadata("com.microsoft.sqlserver.jdbc.SQLServerDriver", "org.hibernate.dialect.SQLServerDialect");
        }
        if (normalized.startsWith("jdbc:h2:")) {
            return new DatabaseMetadata("org.h2.Driver", "org.hibernate.dialect.H2Dialect");
        }

        throw new JakartaBootException(
                "Não foi possível inferir o driver JDBC para a URL: '" + jdbcUrl + "'. " +
                "Informe explicitamente 'jakarta.datasource.driver-class-name'."
        );
    }
}
