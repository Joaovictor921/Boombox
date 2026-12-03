package com.boombox.compat.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;

public final class Screens {
    private Screens() {}

    /** Desenha só os widgets da tela (o fundo já foi desenhado no começo do render). */
    public static void widgets(Screen screen, GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        for (Renderable r : screen.renderables) r.render(g, mouseX, mouseY, partialTick);
    }
}
