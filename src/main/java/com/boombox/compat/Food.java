package com.boombox.compat;

import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ItemLike;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Comida/bebida do 26.3 (FoodProperties + Consumable) no 1.21.1: tudo vai num FoodProperties só; a animação de beber
 * fica guardada aqui e o {@code ItemMixin} a devolve.
 */
public final class Food {
    public static final Map<FoodProperties, UseAnim> ANIMATIONS = Collections.synchronizedMap(new IdentityHashMap<>());
    private static FoodProperties last;
    private static UseAnim lastAnim;

    private Food() {}

    public static FoodProperties of(int nutrition, float saturation, boolean alwaysEat) {
        return of(nutrition, saturation, alwaysEat, Consumable.builder().build());
    }

    public static FoodProperties of(int nutrition, float saturation, boolean alwaysEat, Consumable c) {
        return build(nutrition, saturation, alwaysEat, c, null);
    }

    private static FoodProperties build(int nutrition, float saturation, boolean alwaysEat, Consumable c, ItemLike convertsTo) {
        // no 26.3 o número já é a saturação final (não o modificador), igual ao campo do record do 1.21.1
        FoodProperties.Builder b = new FoodProperties.Builder().nutrition(nutrition);
        if (alwaysEat) b.alwaysEdible();
        if (c.consumeSeconds <= 1.0f) b.fast();
        for (var e : c.effects) b.effect(() -> new net.minecraft.world.effect.MobEffectInstance(e), 1f);
        if (convertsTo != null) b.usingConvertsTo(convertsTo);
        FoodProperties f = b.build();
        // tempo de consumo exato do 26.3
        f = new FoodProperties(f.nutrition(), saturation, f.canAlwaysEat(), c.consumeSeconds, f.usingConvertsTo(), f.effects());
        ANIMATIONS.put(f, c.animation);
        last = f;
        lastAnim = c.animation;
        lastArgs = new Object[]{nutrition, saturation, alwaysEat, c};
        return f;
    }

    private static Object[] lastArgs;

    /** No 26.3 "vira garrafa" ficava no Item.Properties; aqui refaz o último FoodProperties com o item de volta. */
    public static FoodProperties lastConvertingTo(ItemLike item) {
        FoodProperties f = last;
        FoodProperties n = new FoodProperties(f.nutrition(), f.saturation(), f.canAlwaysEat(), f.eatSeconds(),
                java.util.Optional.of(new ItemStack(item)), f.effects());
        ANIMATIONS.put(n, lastAnim);
        return n;
    }

    public static UseAnim animation(FoodProperties f) {
        return f == null ? null : ANIMATIONS.get(f);
    }
}
