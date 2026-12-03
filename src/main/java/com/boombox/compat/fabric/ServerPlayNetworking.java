package com.boombox.compat.fabric;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ServerPlayNetworking {
    public record Context(ServerPlayer player) {
        public MinecraftServer server() {
            return player.server;
        }
    }

    public interface PlayPayloadHandler<T extends CustomPacketPayload> {
        void receive(T payload, Context context);
    }

    private ServerPlayNetworking() {}

    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
        NetBridge.SERVER.put(type, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) handler.receive((T) p, new Context(sp));
        });
        return true;
    }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection == null) return;
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return player.connection != null && player.connection.hasChannel(type);
    }
}
