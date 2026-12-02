package com.boombox.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 4.0: tamanho e brilho do bloco-guia. */
@Mixin(Display.class)
public interface DisplayInvoker {
    @Invoker("setTransformation")
    void boombox$setTransformation(Transformation t);

    @Invoker("setGlowColorOverride")
    void boombox$setGlowColorOverride(int color);

    @Invoker("setViewRange")
    void boombox$setViewRange(float range);
}
