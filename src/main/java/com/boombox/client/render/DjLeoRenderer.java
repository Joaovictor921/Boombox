package com.boombox.client.render;

import com.boombox.BoomboxMod;
import com.boombox.client.ClientBoomboxManager;
import com.boombox.entity.DjLeo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** DJ Leo: corpo de jogador com a skin dele; dança quando tem uma caixa tocando perto. */
public class DjLeoRenderer extends HumanoidMobRenderer<DjLeo, DjLeoRenderer.Model> {
    public static final ResourceLocation TEXTURE = BoomboxMod.id("textures/entity/dj_leo.png");

    public static class State {
        public float ageInTicks;
        public boolean isInvisible;
        public boolean dancing;
        public float bass;
        public boolean sleeping;
        /** Baile à fantasia: o DJ Leo também vai fantasiado (mágico de cartola e máscara). */
        public boolean costume;
    }

    private final float[] levels = new float[2];
    private final State state = new State();

    public DjLeoRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        getModel().s = state;
        addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<DjLeo, Model>(this) {
            @Override
            public void render(com.mojang.blaze3d.vertex.PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                               DjLeo e, float limbSwing, float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
                State s = state;
                var collector = new com.boombox.compat.render.SubmitNodeCollector(buffers);
                if (!s.costume || s.isInvisible) return;
                ps.pushPose();
                getParentModel().head.translateAndRotate(ps);
                Renderers34.costume(ps, collector, light, 7, -8.5f);
                Renderers34.costume(ps, collector, light, 2, -8f);
                ps.popPose();
            }
        });
    }

    @Override
    public void render(DjLeo entity, float yaw, float partialTick, com.mojang.blaze3d.vertex.PoseStack ps,
                       net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        extract(entity, partialTick);
        super.render(entity, yaw, partialTick, ps, buffers, light);
    }

    private void extract(DjLeo entity, float partialTick) {
        state.ageInTicks = entity.tickCount + partialTick;
        state.isInvisible = entity.isInvisible();
        state.sleeping = entity.sleepingDay();
        state.costume = !state.sleeping && com.boombox.bar.Fantasia.tonight(entity.level());
        ClientBoomboxManager.State playing = ClientBoomboxManager.playingNear(Minecraft.getInstance(), entity.position(), 16);
        state.dancing = playing != null;
        if (playing != null) {
            ClientBoomboxManager.levelsOf(playing, levels);
            state.bass = levels[0];
        } else {
            state.bass = 0;
        }
    }

    /** Dormindo: deitado no chão, de barriga para cima. */
    @Override
    protected void setupRotations(DjLeo e, com.mojang.blaze3d.vertex.PoseStack ps, float bob, float bodyRot, float partialTick, float scale) {
        super.setupRotations(e, ps, bob, bodyRot, partialTick, scale);
        if (state.sleeping) {
            ps.translate(0f, 0.25f, 0f);
            ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90f));
        }
    }

    @Override
    public ResourceLocation getTextureLocation(DjLeo e) {
        return TEXTURE;
    }

    /** Modelo de jogador (com a segunda camada da skin) e a dança do DJ. */
    public static class Model extends HumanoidModel<DjLeo> {
        State s;

        public Model(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(DjLeo e, float limbSwing, float limbAmount, float age, float headYaw, float headPitch) {
            super.setupAnim(e, limbSwing, limbAmount, age, headYaw, headPitch);
            if (s.sleeping) {
                head.xRot = 0f;
                head.yRot = 0f;
                rightArm.xRot = leftArm.xRot = 0f;
                rightLeg.xRot = leftLeg.xRot = 0f;
                return;
            }
            if (!s.dancing) return;
            float t = s.ageInTicks;
            float beat = (float) Math.sin(t * 0.65f);             // ~124 batidas por minuto
            float kick = Math.min(1f, s.bass * 1.4f);
            head.xRot += 0.18f + 0.22f * Math.abs(beat) * (0.6f + 0.4f * kick); // balança a cabeça
            if (((int) (t / 80)) % 2 == 0) {
                // uma mão no fone/mesa, a outra para cima no ritmo
                rightArm.xRot = -2.7f + 0.35f * beat;
                rightArm.zRot = 0.25f;
                leftArm.xRot = -1.15f;
                leftArm.yRot = 0.45f + 0.25f * (float) Math.sin(t * 1.3f); // "scratch" na mesa
                leftArm.zRot = 0f;
            } else {
                // as duas mãos para cima
                rightArm.xRot = -2.9f + 0.3f * beat;
                leftArm.xRot = -2.9f - 0.3f * beat;
                rightArm.zRot = 0.35f;
                leftArm.zRot = -0.35f;
            }
            body.yRot = 0.12f * (float) Math.sin(t * 0.325f);
        }
    }
}
