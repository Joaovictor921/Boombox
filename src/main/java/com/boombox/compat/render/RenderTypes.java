package com.boombox.compat.render;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Os nomes do 26.3 (RenderTypes.x) apontando para os do 1.21.1 (RenderType.x). */
public final class RenderTypes {
    private RenderTypes() {}

    public static RenderType entityCutout(ResourceLocation t) { return RenderType.entityCutout(t); }
    public static RenderType entityCutoutNoCull(ResourceLocation t) { return RenderType.entityCutoutNoCull(t); }
    public static RenderType entityTranslucent(ResourceLocation t) { return RenderType.entityTranslucent(t); }
    public static RenderType entitySolid(ResourceLocation t) { return RenderType.entitySolid(t); }
    public static RenderType eyes(ResourceLocation t) { return RenderType.eyes(t); }
    public static RenderType lightning() { return RenderType.lightning(); }
    public static RenderType lines() { return RenderType.lines(); }
}
