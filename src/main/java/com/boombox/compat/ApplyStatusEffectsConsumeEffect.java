package com.boombox.compat;

import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;

public record ApplyStatusEffectsConsumeEffect(List<MobEffectInstance> effects) {
    public ApplyStatusEffectsConsumeEffect(MobEffectInstance effect) {
        this(List.of(effect));
    }
}
