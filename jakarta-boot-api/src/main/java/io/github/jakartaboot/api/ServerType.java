package io.github.jakartaboot.api;

public enum ServerType {
    PAYARA("Payara Server"),
    GLASSFISH("Eclipse GlassFish"),
    TOMCAT("Apache Tomcat"),
    UNKNOWN("Unknown Runtime");

    private final String displayName;

    ServerType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
