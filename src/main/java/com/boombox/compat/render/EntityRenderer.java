package com.boombox.compat.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Renderizador de entidade no estilo 26.3 (cria estado, extrai, envia), ligado ao EntityRenderer do 1.21.1: a cada
 * quadro monta o estado e desenha na hora.
 */
public abstract class EntityRenderer<T extends Entity, S extends EntityRenderState> extends net.minecraft.client.renderer.entity.EntityRenderer<T> {
    protected EntityRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public abstract S createRenderState();

    public void extractRenderState(T e, S s, float partialTick) {
        s.entityType = e.getType();
        Vec3 p = e.getPosition(partialTick);
        s.x = p.x;
        s.y = p.y;
        s.z = p.z;
        s.ageInTicks = e.tickCount + partialTick;
        s.boundingBoxWidth = e.getBbWidth();
        s.boundingBoxHeight = e.getBbHeight();
        s.eyeHeight = e.getEyeHeight();
        s.distanceToCameraSq = entityRenderDispatcher.distanceToSqr(e);
        s.isInvisible = e.isInvisible();
        s.isDiscrete = e.isDiscrete();
        s.displayFireAnimation = e.displayFireAnimation();
        s.shadowRadius = shadowRadius;
        s.partialTick = partialTick;
    }

    public void submit(S s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {}

    @Override
    public void render(T entity, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light) {
        S s = createRenderState();
        s.lightCoords = light;
        extractRenderState(entity, s, partialTick);
        submit(s, poseStack, new SubmitNodeCollector(buffers), CameraRenderState.current());
        super.render(entity, yaw, partialTick, poseStack, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
