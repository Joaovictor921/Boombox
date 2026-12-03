package com.boombox.compat.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ClientPlayNetworking {
    public record Context(Minecraft client) {
        public LocalPlayer player() {
            return client.player;
        }
    }

    public interface PlayPayloadHandler<T extends CustomPacketPayload> {
        void receive(T payload, Context context);
    }

    private ClientPlayNetworking() {}

    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
        NetBridge.CLIENT.put(type, (p, ctx) -> handler.receive((T) p, new Context(Minecraft.getInstance())));
        return true;
    }

    public static void send(CustomPacketPayload payload) {
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(payload);
    }

    public static boolean canSend(CustomPacketPayload.Type<?> type) {
        var c = Minecraft.getInstance().getConnection();
        return c != null && c.hasChannel(type);
    }
}
