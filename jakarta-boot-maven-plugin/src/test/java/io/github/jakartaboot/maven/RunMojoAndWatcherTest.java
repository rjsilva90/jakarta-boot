package io.github.jakartaboot.maven;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class RunMojoAndWatcherTest {

    @Test
    void deveResolverDiretoriosDeDeployParaTodosOsServidores(@TempDir Path home) {
        assertThat(RunMojo.resolveDeployDirectory(home, "wildfly"))
                .isEqualTo(home.resolve("standalone/deployments"));
        assertThat(RunMojo.resolveDeployDirectory(home, "payara"))
                .isEqualTo(home.resolve("glassfish/domains/domain1/autodeploy"));
        assertThat(RunMojo.resolveDeployDirectory(home, "glassfish"))
                .isEqualTo(home.resolve("glassfish/domains/domain1/autodeploy"));
        assertThat(RunMojo.resolveDeployDirectory(home, "liberty"))
                .isEqualTo(home.resolve("usr/servers/defaultServer/dropins"));
        assertThat(RunMojo.resolveDeployDirectory(home, "tomcat"))
                .isEqualTo(home.resolve("webapps"));
    }

    @Test
    void deveDispararLiveReloadQuandoArquivoPropertiesOuClassForAlterado(@TempDir Path watchDir) throws Exception {
        CountDownLatch reloadLatch = new CountDownLatch(1);

        try (LiveReloadWatcher watcher = new LiveReloadWatcher(List.of(watchDir), reloadLatch::countDown)) {
            watcher.startAsync();
            Thread.sleep(100);

            Files.writeString(watchDir.resolve("application.properties"), "jakarta.jpa.show-sql=true");

            boolean triggered = reloadLatch.await(3, TimeUnit.SECONDS);
            assertThat(triggered).isTrue();
        }
    }
}
