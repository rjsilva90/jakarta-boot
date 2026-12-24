package io.github.jakartaboot.api;

import java.util.Map;

public interface ServerAdapter {

    ServerType supportedServer();

    /**
     * Traduz propriedades padronizadas do pool Jakarta Boot para propriedades
     * específicas aceitas pelo servidor de aplicação alvo.
     */
    Map<String, String> translatePoolProperties(DataSourceConfig config);
}
