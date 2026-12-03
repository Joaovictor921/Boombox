package com.boombox.compat.fabric;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Liga os pontos "estilo Fabric" (listas de ouvintes, pacotes, atributos) aos eventos do NeoForge. */
public final class FabricBridge {
    private FabricBridge() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterPayloadHandlersEvent.class, FabricBridge::registerPayloads);
        modBus.addListener(EntityAttributeCreationEvent.class, e ->
                FabricDefaultAttributeRegistry.PENDING.forEach((type, builder) -> e.put(type, builder.get().build())));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerTickEvent.Pre.class, e -> ServerTickEvents.START_SERVER_TICK.forEach(l -> l.onStartTick(e.getServer())));
        bus.addListener(ServerTickEvent.Post.class, e -> ServerTickEvents.END_SERVER_TICK.forEach(l -> l.onEndTick(e.getServer())));
        bus.addListener(ServerStartingEvent.class, e -> ServerLifecycleEvents.SERVER_STARTING.forEach(l -> l.on(e.getServer())));
        bus.addListener(ServerStartedEvent.class, e -> ServerLifecycleEvents.SERVER_STARTED.forEach(l -> l.on(e.getServer())));
        bus.addListener(ServerStoppingEvent.class, e -> ServerLifecycleEvents.SERVER_STOPPING.forEach(l -> l.on(e.getServer())));
        bus.addListener(ServerStoppedEvent.class, e -> ServerLifecycleEvents.SERVER_STOPPED.forEach(l -> l.on(e.getServer())));
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1").optional();
        for (PayloadTypeRegistry.Entry<?> entry : PayloadTypeRegistry.ENTRIES) register(r, entry);
    }

    private static <T extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> void register(
            PayloadRegistrar r, PayloadTypeRegistry.Entry<T> e) {
        if (e.toClient()) r.playToClient(e.type(), e.codec(), (p, ctx) -> NetBridge.handle(p, ctx, true));
        else r.playToServer(e.type(), e.codec(), (p, ctx) -> NetBridge.handle(p, ctx, false));
    }
}
