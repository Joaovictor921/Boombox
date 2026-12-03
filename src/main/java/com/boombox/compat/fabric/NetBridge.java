package com.boombox.compat.fabric;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/** Recebedores de pacote registrados no estilo Fabric, chamados pelos handlers do NeoForge. */
public final class NetBridge {
    public static final Map<CustomPacketPayload.Type<?>, BiConsumer<CustomPacketPayload, IPayloadContext>> SERVER = new ConcurrentHashMap<>();
    public static final Map<CustomPacketPayload.Type<?>, BiConsumer<CustomPacketPayload, IPayloadContext>> CLIENT = new ConcurrentHashMap<>();

    private NetBridge() {}

    public static void handle(CustomPacketPayload payload, IPayloadContext ctx, boolean toClient) {
        var h = (toClient ? CLIENT : SERVER).get(payload.type());
        if (h != null) h.accept(payload, ctx);
    }
}
