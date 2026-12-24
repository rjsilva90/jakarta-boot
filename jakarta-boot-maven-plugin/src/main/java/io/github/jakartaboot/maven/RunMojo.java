package io.github.jakartaboot.maven;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Mojo(name = "run", defaultPhase = LifecyclePhase.PACKAGE)
public class RunMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    @Parameter(property = "server", defaultValue = "wildfly")
    private String server;

    @Parameter(property = "serverHome")
    private File serverHome;

    @Parameter(property = "liveReload", defaultValue = "true")
    private boolean liveReload;

    @Override
    public void execute() throws MojoExecutionException {
        String normalizedServer = server.trim().toLowerCase(Locale.ROOT);
        validateServerTarget(normalizedServer);

        Path baseDir = project.getBasedir().toPath();
        Path outputDir = Path.of(project.getBuild().getOutputDirectory());
        Path webappDir = baseDir.resolve("src/main/webapp");
        Path metaInfResourcesDir = baseDir.resolve("src/main/resources/META-INF/resources");
        Path explodedWarDir = Path.of(project.getBuild().getDirectory(), project.getBuild().getFinalName());
        Path warFile = Path.of(project.getBuild().getDirectory(), project.getBuild().getFinalName() + ".war");

        List<Path> watchDirectories = resolveWatchDirectories(outputDir, webappDir, metaInfResourcesDir);

        getLog().info("==================================================");
        getLog().info(" Jakarta Boot Dev Mode");
        getLog().info(" Servidor Alvo : " + normalizedServer.toUpperCase(Locale.ROOT));
        getLog().info(" Live Reload   : " + (liveReload ? "ATIVADO" : "DESATIVADO"));
        getLog().info("==================================================");

        deployArtifact(warFile, normalizedServer);

        if (liveReload) {
            try (LiveReloadWatcher watcher = new LiveReloadWatcher(
                    watchDirectories,
                    () -> triggerHotReload(warFile, explodedWarDir, webappDir, metaInfResourcesDir, outputDir, normalizedServer)
            )) {
                watcher.startAsync();
                getLog().info("Monitorando alterações em " + watchDirectories + " (Pressione Ctrl+C para encerrar)...");
                Thread.currentThread().join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                getLog().info("Jakarta Boot Dev Mode encerrado.");
            } catch (IOException e) {
                throw new MojoExecutionException("Erro ao iniciar o monitor de Live Reload.", e);
            }
        }
    }

    static List<Path> resolveWatchDirectories(Path outputDir, Path webappDir, Path metaInfResourcesDir) {
        List<Path> dirs = new ArrayList<>();
        dirs.add(outputDir);
        if (Files.exists(webappDir)) {
            dirs.add(webappDir);
        }
        if (Files.exists(metaInfResourcesDir)) {
            dirs.add(metaInfResourcesDir);
        }
        return List.copyOf(dirs);
    }

    private void validateServerTarget(String target) throws MojoExecutionException {
        List<String> supported = List.of("wildfly", "payara", "glassfish", "liberty", "tomcat");
        if (!supported.contains(target)) {
            throw new MojoExecutionException(
                    "Servidor não suportado: '" + target + "'. Valores aceitos: " + supported
            );
        }
    }

    private void deployArtifact(Path warFile, String targetServer) throws MojoExecutionException {
        if (!Files.exists(warFile)) {
            getLog().warn("Artefato WAR ainda não gerado em " + warFile + ". Execute 'mvn package jakarta-boot:run'.");
            return;
        }
        if (serverHome != null && serverHome.exists()) {
            Path deployDir = resolveDeployDirectory(serverHome.toPath(), targetServer);
            try {
                Files.createDirectories(deployDir);
                Path destination = deployDir.resolve(warFile.getFileName());
                Files.copy(warFile, destination, StandardCopyOption.REPLACE_EXISTING);
                if ("wildfly".equals(targetServer)) {
                    Files.writeString(deployDir.resolve(warFile.getFileName() + ".dodeploy"), "");
                }
                getLog().info("Aplicação implantada em: " + destination);
            } catch (IOException e) {
                throw new MojoExecutionException("Falha ao copiar artefato WAR para " + deployDir, e);
            }
        } else {
            getLog().info("Modo gerenciado pronto para '" + targetServer + "' (defina -DserverHome=/caminho/servidor para deploy direto).");
        }
    }

    private void triggerHotReload(
            Path warFile,
            Path explodedWarDir,
            Path webappDir,
            Path metaInfResourcesDir,
            Path outputDir,
            String targetServer
    ) {
        getLog().info("[Live Reload] Alteração detectada em código ou recursos web (.xhtml/.css/.js)! Atualizando contexto...");
        try {
            syncWebResources(webappDir, explodedWarDir);
            syncWebResources(metaInfResourcesDir, outputDir.resolve("META-INF/resources"));
            syncWebResources(metaInfResourcesDir, explodedWarDir.resolve("WEB-INF/classes/META-INF/resources"));

            if (serverHome != null && serverHome.exists()) {
                Path deployDir = resolveDeployDirectory(serverHome.toPath(), targetServer);
                Path deployedExplodedDir = deployDir.resolve(explodedWarDir.getFileName());
                if (Files.isDirectory(deployedExplodedDir)) {
                    syncWebResources(webappDir, deployedExplodedDir);
                    syncWebResources(metaInfResourcesDir, deployedExplodedDir.resolve("WEB-INF/classes/META-INF/resources"));
                    return;
                }
            }
            deployArtifact(warFile, targetServer);
        } catch (MojoExecutionException | IOException e) {
            getLog().error("[Live Reload] Falha durante hot-reload: " + e.getMessage());
        }
    }

    static void syncWebResources(Path sourceDir, Path targetDir) throws IOException {
        if (!Files.isDirectory(sourceDir) || !Files.isDirectory(targetDir)) {
            return;
        }
        Files.walkFileTree(sourceDir, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Path relative = sourceDir.relativize(dir);
                Files.createDirectories(targetDir.resolve(relative));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Path relative = sourceDir.relativize(file);
                Files.copy(file, targetDir.resolve(relative), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    static Path resolveDeployDirectory(Path home, String targetServer) {
        return switch (targetServer) {
            case "wildfly" -> home.resolve("standalone/deployments");
            case "payara", "glassfish" -> home.resolve("glassfish/domains/domain1/autodeploy");
            case "liberty" -> home.resolve("usr/servers/defaultServer/dropins");
            case "tomcat" -> home.resolve("webapps");
            default -> home;
        };
    }
}
