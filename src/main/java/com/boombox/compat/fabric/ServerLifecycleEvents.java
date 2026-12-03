package com.boombox.compat.fabric;

import net.minecraft.server.MinecraftServer;

public final class ServerLifecycleEvents {
    public interface Listener { void on(MinecraftServer server); }
    public static final Listeners<Listener> SERVER_STARTING = new Listeners<>();
    public static final Listeners<Listener> SERVER_STARTED = new Listeners<>();
    public static final Listeners<Listener> SERVER_STOPPING = new Listeners<>();
    public static final Listeners<Listener> SERVER_STOPPED = new Listeners<>();
    private ServerLifecycleEvents() {}
}
