package com.boombox.compat.fabric;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

import java.util.LinkedHashMap;
import java.util.Map;

/** Guarda os atributos; o NeoForge os recebe no EntityAttributeCreationEvent (ver FabricBridge). */
public final class FabricDefaultAttributeRegistry {
    public static final Map<EntityType<? extends LivingEntity>, java.util.function.Supplier<AttributeSupplier.Builder>> PENDING = new LinkedHashMap<>();

    private FabricDefaultAttributeRegistry() {}

    public static void register(EntityType<? extends LivingEntity> type, java.util.function.Supplier<AttributeSupplier.Builder> builder) {
        PENDING.put(type, builder);
    }
}
