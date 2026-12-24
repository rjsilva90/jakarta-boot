package io.github.jakartaboot.api;

public enum ServerType {
    WILDFLY("WildFly / JBoss EAP"),
    PAYARA("Payara Server"),
    GLASSFISH("Eclipse GlassFish"),
    OPEN_LIBERTY("Open Liberty"),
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
