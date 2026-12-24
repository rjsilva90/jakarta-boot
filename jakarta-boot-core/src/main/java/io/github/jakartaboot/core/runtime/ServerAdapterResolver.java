package io.github.jakartaboot.core.runtime;

import io.github.jakartaboot.api.ServerAdapter;
import io.github.jakartaboot.api.ServerType;

import java.util.Optional;
import java.util.ServiceLoader;

public final class ServerAdapterResolver {

    private final Iterable<ServerAdapter> adapters;

    public ServerAdapterResolver() {
        this(ServiceLoader.load(ServerAdapter.class));
    }

    public ServerAdapterResolver(Iterable<ServerAdapter> adapters) {
        this.adapters = adapters;
    }

    public Optional<ServerAdapter> resolve(ServerType serverType) {
        for (ServerAdapter adapter : adapters) {
            if (adapter.supportedServer() == serverType) {
                return Optional.of(adapter);
            }
        }
        return Optional.empty();
    }
}
