package com.boombox.mixin;

import com.boombox.compat.Food;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bebidas do mod (cerveja, quentão, água de coco, drink neon) usam a animação de beber. */
@Mixin(Item.class)
public abstract class ItemMixin {
    @Inject(method = "getUseAnimation", at = @At("HEAD"), cancellable = true)
    private void resenhacraft$drink(ItemStack stack, CallbackInfoReturnable<UseAnim> cir) {
        UseAnim a = Food.animation(stack.get(DataComponents.FOOD));
        if (a != null && a != UseAnim.EAT) cir.setReturnValue(a);
    }
}
