package io.github.jakartaboot.adapters;

import io.github.jakartaboot.api.ServerType;

public final class GlassFishAdapter extends PayaraGlassFishAdapter {

    public GlassFishAdapter() {
        super(ServerType.GLASSFISH);
    }
}
