package com.boombox.compat;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.UseAnim;

import java.util.ArrayList;
import java.util.List;

/** Imita o Consumable do 26.3 (tempo de consumo, animação e efeitos); vira FoodProperties em {@link Food}. */
public final class Consumable {
    public float consumeSeconds = 1.6f;
    public UseAnim animation = UseAnim.EAT;
    public final List<net.minecraft.world.effect.MobEffectInstance> effects = new ArrayList<>();

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final Consumable c = new Consumable();

        public Builder consumeSeconds(float s) { c.consumeSeconds = s; return this; }
        public Builder animation(UseAnim a) { c.animation = a; return this; }
        public Builder sound(SoundEvent s) { return this; }
        public Builder sound(Holder<SoundEvent> s) { return this; }
        public Builder hasConsumeParticles(boolean b) { return this; }
        public Builder onConsume(ApplyStatusEffectsConsumeEffect e) { c.effects.addAll(e.effects()); return this; }
        public Consumable build() { return c; }
    }
}
