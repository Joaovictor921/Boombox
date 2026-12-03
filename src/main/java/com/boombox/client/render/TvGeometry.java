package com.boombox.client.render;

import com.boombox.SpeakerSettings;
import com.boombox.SpeakerType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * 4.0: TV de tela fina num pé (pequena, média e grande). Desligada: tela preta brilhante com a luzinha vermelha.
 * Tocando sem vídeo (música de arquivo): equalizador. Com vídeo: o quadro do vídeo na tela (desenhado à parte).
 * Coordenadas em pixels, frente para -Z, centrada em x = 8.
 */
public final class TvGeometry {
    private TvGeometry() {}

    private static final int CAB = 0, LED = 9, WHITE = 15;
    /** Altura do pé (a tela começa aqui) e a frente da tela. */
    static final float FOOT = 2.2f, FRONT = 7f;

    static float[] screen(SpeakerType t) {
        float w = t.screenWidth(), h = t.screenHeight();
        return new float[]{8 - w / 2, FOOT + 0.8f, 8 + w / 2, FOOT + 0.8f + h};
    }

    public static void draw(SpeakerType t, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, float bass, float treble, SpeakerSettings st) {
        draw(t, pose, vc, light, overlay, bass, treble, st, false);
    }

    /** hasVideo: tem imagem na tela, então não desenha o equalizador por cima dela. */
    public static void draw(SpeakerType t, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, float bass, float treble, SpeakerSettings st, boolean hasVideo) {
        Geo c = new Geo(pose, vc, light, overlay, 8);
        float[] s = screen(t);
        float x0 = s[0], y0 = s[1], x1 = s[2], y1 = s[3];
        // pé: base achatada e haste
        c.color = 0xFF2A2A30;
        float bw = Math.max(5, t.width * 0.28f);
        c.box(8 - bw, 0, 5.5f, 8 + bw, 0.7f, 10.5f, CAB);
        c.box(7, 0.7f, 8.2f, 9, FOOT + 1f, 9.4f, CAB);
        // corpo da TV (moldura fininha) e traseira
        c.color = 0xFF16161A;
        c.box(x0 - 0.6f, y0 - 0.8f, FRONT, x1 + 0.6f, y1 + 0.5f, FRONT + 1.2f, CAB);
        c.box(x0 + 2, y0 + 1, FRONT + 1.2f, x1 - 2, y1 - 1.5f, FRONT + 2.2f, CAB);
        // logo prateado embaixo
        c.color = 0xFF9A9AA6;
        c.box(7.2f, y0 - 0.6f, FRONT - 0.05f, 8.8f, y0 - 0.25f, FRONT, WHITE);
        boolean playing = bass > 0.001f || treble > 0.001f;
        // tela apagada (preta, brilhante)
        c.color = 0xFF050508;
        c.light = Geo.FULL_BRIGHT;
        c.plate(x0, y0, x1, y1, FRONT - 0.15f, FRONT, WHITE, WHITE);
        c.reset();
        // luzinha: vermelha (em espera) ou verde (tocando)
        c.glow(playing ? 0xFF30E060 : 0xFFE03030);
        c.box(x1 - 1.6f, y0 - 0.65f, FRONT - 0.08f, x1 - 1.0f, y0 - 0.3f, FRONT, LED);
        c.reset();
        if (playing && !hasVideo) equalizer(c, x0, y0, x1, y1, bass, treble, st);
    }

    /** Barras que pulam com o som (música sem imagem); o vídeo, quando tem, é desenhado por cima. */
    private static void equalizer(Geo c, float x0, float y0, float x1, float y1, float bass, float treble, SpeakerSettings st) {
        int bars = 16;
        double t = System.nanoTime() / 1e9;
        float gap = (x1 - x0) / bars, h = y1 - y0;
        for (int i = 0; i < bars; i++) {
            float f = i / (float) (bars - 1);
            float level = (1 - f) * bass + f * treble;
            float wob = (float) (0.55 + 0.45 * Math.sin(t * (3 + i * 0.41) + i * 1.3));
            float bh = Math.max(0.3f, h * 0.8f * Math.min(1f, level * (0.6f + 0.6f * wob)));
            int color = switch (st.light()) {
                case SpeakerSettings.LIGHT_FIXED -> 0xFF000000 | st.colorRgb();
                case SpeakerSettings.LIGHT_OFF -> 0xFF404048;
                default -> PartyGeometry.hsv((float) (t * 0.05) + f * 0.8f, 0.9f, 1f);
            };
            c.glow(color);
            float bx = x1 - (i + 1) * gap;
            c.plate(bx + gap * 0.18f, y0 + h * 0.08f, bx + gap * 0.82f, y0 + h * 0.08f + bh, FRONT - 0.3f, FRONT - 0.2f, LED, LED);
            c.reset();
        }
    }

    /** Quadro do vídeo por cima da tela (com brilho próprio). */
    public static void video(SpeakerType t, Identifier tex, PoseStack ps, SubmitNodeCollector collector) {
        float[] s = screen(t);
        quad(tex, ps, collector, s[0] / 16f, s[1] / 16f, s[2] / 16f, s[3] / 16f, (FRONT - 0.35f) / 16f, 0f, 1f, 0f, 1f);
    }

    /**
     * Desenha a textura num retângulo da frente (-Z). u0..u1 e v0..v1 = pedaço da imagem (o painel de TV usa só uma
     * parte). Quem olha de frente vê +X à esquerda.
     */
    static void quad(Identifier tex, PoseStack ps, SubmitNodeCollector collector, float a, float bottom, float b, float top, float z,
                     float u0, float u1, float v0, float v1) {
        collector.submitCustomGeometry(ps, RenderTypes.eyes(tex), (pose, vc) -> {
            vertex(vc, pose, a, bottom, z, u1, v1);
            vertex(vc, pose, a, top, z, u1, v0);
            vertex(vc, pose, b, top, z, u0, v0);
            vertex(vc, pose, b, bottom, z, u0, v1);
        });
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        vc.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(Geo.FULL_BRIGHT).setNormal(pose, 0, 0, -1);
    }

    public static float[][] extents(SpeakerType t) {
        float[] s = screen(t);
        return new float[][]{{(s[0] - 0.7f) / 16, 0, 5f / 16}, {(s[2] + 0.7f) / 16, (s[3] + 0.6f) / 16, 11f / 16}};
    }
}
