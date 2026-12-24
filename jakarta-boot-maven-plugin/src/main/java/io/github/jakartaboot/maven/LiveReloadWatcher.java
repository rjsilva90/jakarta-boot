package io.github.jakartaboot.maven;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LiveReloadWatcher implements AutoCloseable {

    private static final Set<String> WATCHED_EXTENSIONS = Set.of(
            ".class",
            ".properties",
            ".xhtml",
            ".css",
            ".js"
    );

    private final WatchService watchService;
    private final List<Path> directoriesToWatch;
    private final Runnable onReloadCallback;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public LiveReloadWatcher(List<Path> directoriesToWatch, Runnable onReloadCallback) throws IOException {
        this.watchService = FileSystems.getDefault().newWatchService();
        this.directoriesToWatch = List.copyOf(directoriesToWatch);
        this.onReloadCallback = onReloadCallback;

        for (Path dir : this.directoriesToWatch) {
            if (Files.exists(dir)) {
                registerRecursively(dir);
            }
        }
    }

    private void registerRecursively(Path root) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                dir.register(
                        watchService,
                        StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_MODIFY,
                        StandardWatchEventKinds.ENTRY_DELETE
                );
                return FileVisitResult.CONTINUE;
            }
        });
    }

    public void startAsync() {
        running.set(true);
        Thread.ofVirtual().name("jakarta-boot-live-reload").start(this::watchLoop);
    }

    private void watchLoop() {
        while (running.get()) {
            WatchKey key;
            try {
                key = watchService.take();
            } catch (InterruptedException | ClosedWatchServiceException e) {
                Thread.currentThread().interrupt();
                break;
            }

            boolean shouldTriggerReload = false;
            Path watchedDir = (Path) key.watchable();

            for (WatchEvent<?> event : key.pollEvents()) {
                if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                    continue;
                }
                Path changedFile = watchedDir.resolve((Path) event.context());
                String fileName = changedFile.getFileName().toString();

                if (Files.isDirectory(changedFile) && event.kind() == StandardWatchEventKinds.ENTRY_CREATE) {
                    try {
                        registerRecursively(changedFile);
                    } catch (IOException ignored) {
                    }
                }

                if (isWatchedFile(fileName)) {
                    shouldTriggerReload = true;
                }
            }

            if (!key.reset()) {
                break;
            }

            if (shouldTriggerReload) {
                onReloadCallback.run();
            }
        }
    }

    private boolean isWatchedFile(String fileName) {
        return WATCHED_EXTENSIONS.stream().anyMatch(fileName::endsWith);
    }

    @Override
    public void close() throws IOException {
        running.set(false);
        watchService.close();
    }
}
