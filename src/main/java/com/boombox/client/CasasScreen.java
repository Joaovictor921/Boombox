package com.boombox.client;

import com.boombox.village.Casas;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 3.10: catálogo do pedreiro: as plantas de casa, separadas pelo tamanho do terreno. */
public class CasasScreen extends Screen {
    private record Item(String id, String name, int lot, int price, String credit, String about) {}

    private final List<Item> items = new ArrayList<>();
    private int emeralds;
    private Item hover;

    public CasasScreen(String data) {
        super(Component.literal("Casa própria"));
        String[] lines = data.split("\n");
        try {
            emeralds = Integer.parseInt(lines[0].trim());
        } catch (RuntimeException ignored) {
            emeralds = 0;
        }
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            if (f.length < 6) continue;
            try {
                items.add(new Item(f[0], f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]), f[4], f[5]));
            } catch (RuntimeException ignored) {
                // linha estragada
            }
        }
    }

    private int left() {
        return width / 2 - 210;
    }

    private int top() {
        return height / 2 - 105;
    }

    @Override
    protected void init() {
        clearWidgets();
        int[] row = new int[4];
        for (Item it : items) {
            int x = left() + it.lot * 106, y = top() + 34 + row[it.lot]++ * 24;
            boolean can = emeralds >= it.price || (minecraft != null && minecraft.player != null && minecraft.player.isCreative());
            Button b = Button.builder(Component.literal((can ? "§f" : "§7") + it.name), btn -> {
                Client38.send(Casas.A_CASA_BUY, it.id);
                onClose();
            }).bounds(x, y, 100, 20).build();
            b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("§e" + it.name + "\n§f" + it.about
                    + "\n§a" + it.price + " esmeraldas" + (it.credit.equals("Boombox") ? "" : "\n§7Casa de " + it.credit + " (licença MIT)"))));
            addRenderableWidget(b);
        }
        addRenderableWidget(Button.builder(Component.literal("Fechar"), b -> onClose()).bounds(width / 2 - 50, top() + 196, 100, 18).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int left = left(), top = top();
        g.fill(left - 8, top - 8, left + 428, top + 222, 0xE0201810);
        g.outline(left - 8, top - 8, 436, 230, 0xFFB08850);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(font, "§6§l⌂ Casa própria §r§7— " + Casas.PEDREIRO_NAME, width / 2, top - 2, 0xFFFFFFFF);
        for (int l = 0; l < 4; l++) {
            int x = left + l * 106;
            g.text(font, "§l§e" + Casas.LOTS[l], x, top + 12, 0xFFFFFFFF, false);
            g.text(font, "§7" + Casas.LOT_SIZE[l] + "x" + Casas.LOT_SIZE[l] + " • §a" + Casas.LOT_PRICE[l] + " esm.", x, top + 22, 0xFFFFFFFF, false);
        }
        g.centeredText(font, "§fVocê tem §a" + emeralds + " esmeraldas§f. Compre a planta e clique no chão onde quer a casa.", width / 2, top + 168, 0xFFFFFFFF);
        g.centeredText(font, "§7Passe o mouse numa casa para ver como ela é.", width / 2, top + 180, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
