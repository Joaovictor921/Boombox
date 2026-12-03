package com.boombox.compat.fabric;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

public final class PlayerLookup {
    private PlayerLookup() {}

    public static Collection<ServerPlayer> all(MinecraftServer server) {
        return server.getPlayerList().getPlayers();
    }
}
