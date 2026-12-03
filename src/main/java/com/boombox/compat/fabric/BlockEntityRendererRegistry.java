package com.boombox.compat.fabric;

import com.boombox.compat.render.BlockEntityRenderState;
import com.boombox.compat.render.BlockEntityRenderer;
import com.boombox.compat.render.BlockEntityRendererAdapter;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.function.Function;

/** Registra renderizadores de bloco no evento do NeoForge (só vale dentro do RegisterRenderers). */
public final class BlockEntityRendererRegistry {
    public static EntityRenderersEvent.RegisterRenderers event;

    private BlockEntityRendererRegistry() {}

    public static <T extends BlockEntity, S extends BlockEntityRenderState> void register(
            BlockEntityType<? extends T> type, Function<BlockEntityRendererProvider.Context, ? extends BlockEntityRenderer<T, S>> factory) {
        @SuppressWarnings("unchecked") BlockEntityType<T> t = (BlockEntityType<T>) type;
        event.registerBlockEntityRenderer(t, BlockEntityRendererAdapter.wrap(factory));
    }
}
