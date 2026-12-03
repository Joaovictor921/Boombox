package com.boombox.compat.render;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class ItemModelResolver {
    public static final ItemModelResolver INSTANCE = new ItemModelResolver();

    public void updateForTopItem(ItemStackRenderState r, ItemStack stack, ItemDisplayContext ctx, Level level, LivingEntity owner, int seed) {
        r.stack = stack.copy();
        r.context = ctx;
        r.level = level;
        r.seed = seed;
    }
}
