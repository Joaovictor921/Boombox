package com.boombox.compat.fabric;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

public final class EntityRendererRegistry {
    public static EntityRenderersEvent.RegisterRenderers event;

    private EntityRendererRegistry() {}

    public static <T extends Entity> void register(EntityType<? extends T> type, EntityRendererProvider<T> factory) {
        @SuppressWarnings("unchecked") EntityType<T> t = (EntityType<T>) type;
        event.registerEntityRenderer(t, factory);
    }
}
