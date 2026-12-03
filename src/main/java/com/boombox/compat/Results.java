package com.boombox.compat;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;

/** No 26.3 "use" e "useItemOn" devolvem InteractionResult; no 1.21.1 são InteractionResultHolder / ItemInteractionResult. */
public final class Results {
    private Results() {}

    public static InteractionResultHolder<ItemStack> hold(InteractionResult r, ItemStack stack) {
        return new InteractionResultHolder<>(r, stack);
    }

    public static InteractionResultHolder<ItemStack> hold(InteractionResultHolder<ItemStack> r, ItemStack stack) {
        return r;
    }

    public static ItemInteractionResult item(InteractionResult r) {
        return switch (r) {
            case SUCCESS, SUCCESS_NO_ITEM_USED -> ItemInteractionResult.SUCCESS;
            case CONSUME -> ItemInteractionResult.CONSUME;
            case CONSUME_PARTIAL -> ItemInteractionResult.CONSUME_PARTIAL;
            case FAIL -> ItemInteractionResult.FAIL;
            case PASS -> ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        };
    }

    public static ItemInteractionResult item(ItemInteractionResult r) {
        return r;
    }
}
