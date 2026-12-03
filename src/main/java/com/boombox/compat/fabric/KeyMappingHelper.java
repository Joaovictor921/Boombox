package com.boombox.compat.fabric;

import net.minecraft.client.KeyMapping;

import java.util.ArrayList;
import java.util.List;

public final class KeyMappingHelper {
    public static final List<KeyMapping> PENDING = new ArrayList<>();

    private KeyMappingHelper() {}

    public static KeyMapping registerKeyMapping(KeyMapping k) {
        PENDING.add(k);
        return k;
    }
}
