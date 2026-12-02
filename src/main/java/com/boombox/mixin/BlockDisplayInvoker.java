package com.boombox.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 4.0: bloco-guia (mostra o bloco que vai em cada lugar quando você constrói sozinho). */
@Mixin(Display.BlockDisplay.class)
public interface BlockDisplayInvoker {
    @Invoker("setBlockState")
    void boombox$setBlockState(BlockState state);
}
