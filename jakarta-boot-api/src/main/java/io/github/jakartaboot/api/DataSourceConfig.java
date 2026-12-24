package io.github.jakartaboot.api;

public record DataSourceConfig(
        String name,
        String jndiName,
        String url,
        String username,
        String password,
        String driverClassName,
        String dialect,
        int minPoolSize,
        int maxPoolSize,
        long idleTimeoutMs,
        long connectionTimeoutMs
) {
    public boolean isDefault() {
        return "default".equals(name);
    }
}
