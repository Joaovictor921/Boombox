package com.boombox.compat.render;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;

/** Imita o EntityRenderState do 26.3. */
public class EntityRenderState {
    public EntityType<?> entityType;
    public double x, y, z;
    public float ageInTicks;
    public float boundingBoxWidth, boundingBoxHeight, eyeHeight;
    public double distanceToCameraSq;
    public boolean isInvisible, isDiscrete, displayFireAnimation;
    public int lightCoords;
    public float shadowRadius;
    public Component nameTag;
    /** Partial tick do quadro (o 26.3 não guarda, mas ajuda aqui). */
    public float partialTick;
}
