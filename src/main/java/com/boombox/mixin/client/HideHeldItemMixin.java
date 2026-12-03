package com.boombox.mixin.client;

import com.boombox.BoomboxItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Caixa na mão (e pulseira de luz) não aparecem como item comum: a HeldBoomboxLayer / BraceletLayer desenham. */
@Mixin(ItemInHandLayer.class)
public abstract class HideHeldItemMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void resenhacraft$hide(LivingEntity entity, ItemStack stack, ItemDisplayContext ctx, HumanoidArm arm, PoseStack ps,
                                   MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!(entity instanceof Player)) return;
        if (BoomboxItem.isBoombox(stack) || stack.is(com.boombox.bar.BarBlocks.GLOW_BRACELET)) ci.cancel();
    }
}
