package com.boombox.compat.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/** Imita o GuiGraphicsExtractor do 26.3 por cima do GuiGraphics do 1.21.1. */
public class GuiGraphicsExtractor {
    public final GuiGraphics gg;

    public GuiGraphicsExtractor(GuiGraphics gg) {
        this.gg = gg;
    }

    public PoseStack pose() { return gg.pose(); }
    public int guiWidth() { return gg.guiWidth(); }
    public int guiHeight() { return gg.guiHeight(); }

    public void fill(int x0, int y0, int x1, int y1, int color) { gg.fill(x0, y0, x1, y1, color); }
    public void fillGradient(int x0, int y0, int x1, int y1, int top, int bottom) { gg.fillGradient(x0, y0, x1, y1, top, bottom); }
    public void outline(int x, int y, int w, int h, int color) { gg.renderOutline(x, y, w, h, color); }

    public void text(Font f, String s, int x, int y, int color) { gg.drawString(f, s, x, y, color, true); }
    public void text(Font f, String s, int x, int y, int color, boolean shadow) { gg.drawString(f, s, x, y, color, shadow); }
    public void text(Font f, FormattedCharSequence s, int x, int y, int color) { gg.drawString(f, s, x, y, color, true); }
    public void text(Font f, FormattedCharSequence s, int x, int y, int color, boolean shadow) { gg.drawString(f, s, x, y, color, shadow); }
    public void text(Font f, Component s, int x, int y, int color) { gg.drawString(f, s, x, y, color, true); }
    public void text(Font f, Component s, int x, int y, int color, boolean shadow) { gg.drawString(f, s, x, y, color, shadow); }

    public void centeredText(Font f, String s, int x, int y, int color) { gg.drawCenteredString(f, s, x, y, color); }
    public void centeredText(Font f, Component s, int x, int y, int color) { gg.drawCenteredString(f, s, x, y, color); }
    public void centeredText(Font f, FormattedCharSequence s, int x, int y, int color) { gg.drawCenteredString(f, s, x, y, color); }

    /** blit(textura, x, y, u, v, largura, altura, larguraUV, alturaUV, larguraTextura, alturaTextura). */
    public void blit(ResourceLocation tex, int x, int y, float u, float v, int w, int h, int uw, int vh, int texW, int texH) {
        gg.blit(tex, x, y, w, h, u, v, uw, vh, texW, texH);
    }
}
