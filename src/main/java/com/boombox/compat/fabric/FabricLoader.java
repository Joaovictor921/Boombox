package com.boombox.compat.fabric;

import net.neoforged.fml.ModList;

public final class FabricLoader {
    private static final FabricLoader INSTANCE = new FabricLoader();

    public static FabricLoader getInstance() {
        return INSTANCE;
    }

    public boolean isModLoaded(String id) {
        return ModList.get() != null && ModList.get().isLoaded(id);
    }
}
