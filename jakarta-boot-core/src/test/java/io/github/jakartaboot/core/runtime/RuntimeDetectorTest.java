package io.github.jakartaboot.core.runtime;

import io.github.jakartaboot.api.ServerType;
import org.junit.jupiter.api.Test;

import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RuntimeDetectorTest {

    @Test
    void deveDetectarWildFly() {
        Properties props = new Properties();
        props.setProperty("jboss.home.dir", "/opt/wildfly");
        RuntimeDetector detector = new RuntimeDetector(c -> false, props);

        assertThat(detector.detect()).isEqualTo(ServerType.WILDFLY);
    }

    @Test
    void deveDetectarPayaraDiferenciandoDeGlassFish() {
        Properties props = new Properties();
        props.setProperty("com.sun.aas.instanceRoot", "/opt/payara/domains/domain1");
        Set<String> presentClasses = Set.of("fish.payara.nucleus.PayaraServer");

        RuntimeDetector detector = new RuntimeDetector(presentClasses::contains, props);

        assertThat(detector.detect()).isEqualTo(ServerType.PAYARA);
    }

    @Test
    void deveDetectarGlassFish() {
        Properties props = new Properties();
        props.setProperty("com.sun.aas.instanceRoot", "/opt/glassfish/domains/domain1");

        RuntimeDetector detector = new RuntimeDetector(c -> false, props);

        assertThat(detector.detect()).isEqualTo(ServerType.GLASSFISH);
    }

    @Test
    void deveDetectarOpenLiberty() {
        Properties props = new Properties();
        props.setProperty("wlp.install.dir", "/opt/ol/wlp");

        RuntimeDetector detector = new RuntimeDetector(c -> false, props);

        assertThat(detector.detect()).isEqualTo(ServerType.OPEN_LIBERTY);
    }

    @Test
    void deveDetectarTomcat() {
        Properties props = new Properties();
        props.setProperty("catalina.home", "/usr/local/tomcat");

        RuntimeDetector detector = new RuntimeDetector(c -> false, props);

        assertThat(detector.detect()).isEqualTo(ServerType.TOMCAT);
    }

    @Test
    void deveRetornarUnknownQuandoNenhumServidorForIdentificado() {
        RuntimeDetector detector = new RuntimeDetector(c -> false, new Properties());
        assertThat(detector.detect()).isEqualTo(ServerType.UNKNOWN);
    }
}
