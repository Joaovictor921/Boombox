package com.boombox.mixin.client;

import com.boombox.client.ClientBoomboxManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Grave forte perto de uma caixa grande faz a câmera tremer de leve. */
@Mixin(GameRenderer.class)
public abstract class CameraShakeMixin {
    @Inject(method = "bobHurt", at = @At("TAIL"))
    private void resenhacraft$bassShake(PoseStack ps, float partialTicks, CallbackInfo ci) {
        float s = ClientBoomboxManager.cameraShake(Minecraft.getInstance());
        if (s <= 0.001f) return;
        double t = System.nanoTime() / 1e9;
        // vibração rápida (~45 Hz) com um pouco de irregularidade, no máximo ~0,7 grau
        float a = (float) (Math.sin(t * 2 * Math.PI * 45) * 0.6 + Math.sin(t * 2 * Math.PI * 31 + 1.3) * 0.4);
        float b = (float) (Math.sin(t * 2 * Math.PI * 38 + 0.7) * 0.6 + Math.sin(t * 2 * Math.PI * 53) * 0.4);
        ps.mulPose(Axis.ZP.rotationDegrees(a * 0.7f * s));
        ps.mulPose(Axis.XP.rotationDegrees(b * 0.45f * s));
    }
}
