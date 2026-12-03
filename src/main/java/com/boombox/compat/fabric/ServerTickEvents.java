package com.boombox.compat.fabric;

import net.minecraft.server.MinecraftServer;

public final class ServerTickEvents {
    public interface EndTick { void onEndTick(MinecraftServer server); }
    public interface StartTick { void onStartTick(MinecraftServer server); }
    public static final Listeners<StartTick> START_SERVER_TICK = new Listeners<>();
    public static final Listeners<EndTick> END_SERVER_TICK = new Listeners<>();
    private ServerTickEvents() {}
}
