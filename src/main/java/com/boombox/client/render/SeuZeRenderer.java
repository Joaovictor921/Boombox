package com.boombox.client.render;

import com.boombox.BoomboxMod;
import com.boombox.entity.SeuZe;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Seu Zé: corpo de jogador com a skin dele (regata branca, bigodão grisalho, chinelo). */
public class SeuZeRenderer extends HumanoidMobRenderer<SeuZe, HumanoidModel<SeuZe>> {
    private static final ResourceLocation TEXTURE = BoomboxMod.id("textures/entity/seu_ze.png");

    public SeuZeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(SeuZe e) {
        return TEXTURE;
    }
}
