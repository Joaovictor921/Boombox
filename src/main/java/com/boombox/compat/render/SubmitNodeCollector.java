package com.boombox.compat.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FormattedCharSequence;

/**
 * Imita o SubmitNodeCollector do 26.3: lá os desenhos são "enviados" e feitos depois; aqui (1.21.1) são feitos na hora,
 * direto no MultiBufferSource do quadro.
 */
public class SubmitNodeCollector {
    public interface CustomGeometryRenderer extends com.boombox.compat.render.CustomGeometryRenderer {}

    private final MultiBufferSource buffers;

    public SubmitNodeCollector(MultiBufferSource buffers) {
        this.buffers = buffers;
    }

    public MultiBufferSource buffers() {
        return buffers;
    }

    /** No 26.3 define a ordem de desenho; aqui os tipos translúcidos já são desenhados no fim do lote. */
    public SubmitNodeCollector order(int order) {
        return this;
    }

    public void submitCustomGeometry(PoseStack poseStack, RenderType type, com.boombox.compat.render.CustomGeometryRenderer renderer) {
        renderer.render(poseStack.last(), buffers.getBuffer(type));
    }

    public void submitText(PoseStack poseStack, float x, float y, FormattedCharSequence text, boolean dropShadow,
                           Font.DisplayMode mode, int light, int color, int backgroundColor, int outlineColor) {
        Font font = Minecraft.getInstance().font;
        font.drawInBatch(text, x, y, color, dropShadow, poseStack.last().pose(), buffers, mode, backgroundColor, light);
    }
}
