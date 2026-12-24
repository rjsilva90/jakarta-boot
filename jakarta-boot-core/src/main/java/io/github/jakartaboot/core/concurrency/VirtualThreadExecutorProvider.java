package io.github.jakartaboot.core.concurrency;

import io.github.jakartaboot.core.config.BootConfiguration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VirtualThreadExecutorProvider implements AutoCloseable {

    public VirtualThreadExecutorProvider() {
        this.virtualThreadsEnabled = false;
        this.executorService = null;
    }

    private final boolean virtualThreadsEnabled;
    private final ExecutorService executorService;

    public VirtualThreadExecutorProvider(BootConfiguration config) {
        this.virtualThreadsEnabled = config.getBoolean("jakarta.threads.virtual.enabled", false);
        this.executorService = virtualThreadsEnabled
                ? Executors.newVirtualThreadPerTaskExecutor()
                : Executors.newCachedThreadPool();
    }

    public boolean isVirtualThreadsEnabled() {
        return virtualThreadsEnabled;
    }

    public ExecutorService getExecutorService() {
        return executorService;
    }

    @Override
    public void close() {
        executorService.shutdown();
    }
}
