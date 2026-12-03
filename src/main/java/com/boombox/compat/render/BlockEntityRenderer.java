package com.boombox.compat.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Renderizador de bloco no estilo 26.3 (estado + envio); o {@link BlockEntityRendererAdapter} liga no 1.21.1. */
public interface BlockEntityRenderer<T extends BlockEntity, S extends BlockEntityRenderState> {
    S createRenderState();

    default void extractRenderState(T be, S state, float partialTick, Vec3 cameraPos, CrumblingOverlay crumbling) {
        state.blockPos = be.getBlockPos();
        state.blockEntityType = be.getType();
        state.breakProgress = crumbling;
    }

    void submit(S state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera);

    default boolean shouldRenderOffScreen() {
        return false;
    }

    default int getViewDistance() {
        return 64;
    }

    default boolean shouldRender(T be, Vec3 cameraPos) {
        return Vec3.atCenterOf(be.getBlockPos()).closerThan(cameraPos, getViewDistance());
    }
}
