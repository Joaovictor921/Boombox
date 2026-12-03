package com.boombox.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * Luz que soma na cena (como o raio do jogo), mas que NÃO grava profundidade: o feixe nunca esconde nada
 * que é desenhado depois dele (telões, água, partículas, telas de outros mods). Antes as bordas
 * transparentes dos feixes "furavam" telas desenhadas depois, deixando manchas escuras.
 */
public final class BeamRenderType extends RenderType {
    public static final RenderType BEAM = create("resenhacraft_rave_beam", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setWriteMaskState(COLOR_WRITE)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    private static Boolean irisPresent;
    private static java.lang.reflect.Method irisInUse;
    private static Object irisApi;

    /**
     * Tipo de desenho dos feixes agora. Com um shader pack do Iris ligado, usa o tipo do raio do próprio jogo
     * (que os shaders já sabem desenhar e fazer brilhar); o nosso tipo especial ficaria invisível nos shaders.
     */
    public static RenderType beam() {
        return shadersOn() ? com.boombox.compat.render.RenderTypes.lightning() : BEAM;
    }

    private static boolean shadersOn() {
        if (irisPresent == null) {
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = c.getMethod("getInstance").invoke(null);
                irisInUse = c.getMethod("isShaderPackInUse");
                irisPresent = true;
            } catch (Throwable t) {
                irisPresent = false;
            }
        }
        if (!irisPresent) return false;
        try {
            return (boolean) irisInUse.invoke(irisApi);
        } catch (Throwable t) {
            return false;
        }
    }

    private BeamRenderType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                           Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }
}
