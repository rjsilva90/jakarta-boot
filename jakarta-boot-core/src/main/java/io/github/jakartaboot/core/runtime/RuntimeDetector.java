package io.github.jakartaboot.core.runtime;

import io.github.jakartaboot.api.ServerType;

import java.util.Properties;
import java.util.function.Predicate;

public final class RuntimeDetector {

    private final Predicate<String> classPresenceChecker;
    private final Properties systemProperties;

    public RuntimeDetector() {
        this(RuntimeDetector::isClassPresent, System.getProperties());
    }

    // Construtor para testes unitários isolados
    RuntimeDetector(Predicate<String> classPresenceChecker, Properties systemProperties) {
        this.classPresenceChecker = classPresenceChecker;
        this.systemProperties = systemProperties;
    }

    public ServerType detect() {
        // 1. Verificação por System Properties específicas de servidor
        if (systemProperties.containsKey("jboss.home.dir") || classPresenceChecker.test("org.jboss.as.server.ServerEnvironment")) {
            return ServerType.WILDFLY;
        }
        if (systemProperties.containsKey("com.sun.aas.instanceRoot")) {
            // Diferencia Payara de GlassFish padrão
            if (classPresenceChecker.test("fish.payara.nucleus.PayaraServer")) {
                return ServerType.PAYARA;
            }
            return ServerType.GLASSFISH;
        }
        if (systemProperties.containsKey("wlp.install.dir") || classPresenceChecker.test("com.ibm.ws.kernel.boot.Bootstrap")) {
            return ServerType.OPEN_LIBERTY;
        }
        if (systemProperties.containsKey("catalina.home") || classPresenceChecker.test("org.apache.catalina.startup.Catalina")) {
            return ServerType.TOMCAT;
        }

        // 2. Fallback por classes marcadoras caso System Properties tenham sido omitidas
        if (classPresenceChecker.test("fish.payara.nucleus.PayaraServer")) {
            return ServerType.PAYARA;
        }
        if (classPresenceChecker.test("org.glassfish.embeddable.GlassFish")) {
            return ServerType.GLASSFISH;
        }

        return ServerType.UNKNOWN;
    }

    private static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, Thread.currentThread().getContextClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
