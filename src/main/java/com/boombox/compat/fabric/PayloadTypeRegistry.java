package com.boombox.compat.fabric;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/** Guarda os tipos de pacote; o NeoForge os registra no RegisterPayloadHandlersEvent (ver FabricBridge). */
public final class PayloadTypeRegistry {
    public record Entry<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type,
                                                      StreamCodec<? super RegistryFriendlyByteBuf, T> codec, boolean toClient) {}

    public static final List<Entry<?>> ENTRIES = new ArrayList<>();
    private static final PayloadTypeRegistry CLIENTBOUND = new PayloadTypeRegistry(true);
    private static final PayloadTypeRegistry SERVERBOUND = new PayloadTypeRegistry(false);

    private final boolean toClient;

    private PayloadTypeRegistry(boolean toClient) {
        this.toClient = toClient;
    }

    public static PayloadTypeRegistry clientboundPlay() {
        return CLIENTBOUND;
    }

    public static PayloadTypeRegistry serverboundPlay() {
        return SERVERBOUND;
    }

    public <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        ENTRIES.add(new Entry<>(type, codec, toClient));
    }
}
