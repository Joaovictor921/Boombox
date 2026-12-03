package com.boombox.compat.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Liga um renderizador no estilo 26.3 ao BlockEntityRenderer do 1.21.1. */
public class BlockEntityRendererAdapter<T extends BlockEntity, S extends BlockEntityRenderState>
        implements net.minecraft.client.renderer.blockentity.BlockEntityRenderer<T> {
    private final BlockEntityRenderer<T, S> inner;

    public BlockEntityRendererAdapter(BlockEntityRenderer<T, S> inner) {
        this.inner = inner;
    }

    public static <T extends BlockEntity, S extends BlockEntityRenderState> BlockEntityRendererProvider<T> wrap(
            java.util.function.Function<BlockEntityRendererProvider.Context, ? extends BlockEntityRenderer<T, S>> factory) {
        return ctx -> new BlockEntityRendererAdapter<>(factory.apply(ctx));
    }

    @Override
    public void render(T be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        CameraRenderState cam = CameraRenderState.current();
        S state = inner.createRenderState();
        state.lightCoords = light;
        inner.extractRenderState(be, state, partialTick, cam.pos, null);
        inner.submit(state, poseStack, new SubmitNodeCollector(buffers), cam);
    }

    @Override
    public boolean shouldRenderOffScreen(T be) {
        return inner.shouldRenderOffScreen();
    }

    @Override
    public int getViewDistance() {
        return inner.getViewDistance();
    }

    @Override
    public boolean shouldRender(T be, Vec3 cameraPos) {
        return inner.shouldRender(be, cameraPos);
    }

    @Override
    public AABB getRenderBoundingBox(T be) {
        return inner.shouldRenderOffScreen() ? AABB.INFINITE : new AABB(be.getBlockPos()).inflate(1);
    }
}
