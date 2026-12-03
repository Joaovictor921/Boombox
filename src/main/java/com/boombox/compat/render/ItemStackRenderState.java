package com.boombox.compat.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Imita o ItemStackRenderState do 26.3: guarda o item e desenha com o ItemRenderer do 1.21.1. */
public class ItemStackRenderState {
    ItemStack stack = ItemStack.EMPTY;
    ItemDisplayContext context = ItemDisplayContext.FIXED;
    Level level;
    int seed;

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public void submit(PoseStack ps, SubmitNodeCollector collector, int light, int overlay, int outlineColor) {
        if (stack.isEmpty()) return;
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, context, light, overlay, ps, collector.buffers(), level, seed);
    }
}
