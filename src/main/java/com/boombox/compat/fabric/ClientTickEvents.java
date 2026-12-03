package com.boombox.compat.fabric;

import net.minecraft.client.Minecraft;

public final class ClientTickEvents {
    public interface Listener { void onTick(Minecraft client); }
    public static final Listeners<Listener> START_CLIENT_TICK = new Listeners<>();
    public static final Listeners<Listener> END_CLIENT_TICK = new Listeners<>();
    private ClientTickEvents() {}
}
