package com.boombox.client;

import com.boombox.BoomboxMod;
import com.boombox.village.Casas;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import com.boombox.compat.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 4.0: catálogo do pedreiro. Lista das casas (filtro por estilo) à esquerda; à direita a imagem de como a casa fica,
 * tamanho, preço, materiais e os dois jeitos de construir (o pedreiro constrói ou você constrói com os blocos-guia).
 */
public class CasasScreen extends Screen {
    private record Item(String id, String name, String style, String credit, int lot, int price, int selfPrice, int blocks, String size, String mats, String about, int fee) {}

    private final List<Item> items = new ArrayList<>();
    private final List<String> styles = new ArrayList<>();
    private int emeralds;
    private boolean creative, book;
    private int styleIdx = -1, scroll, selected;
    private static final int ROWS = 10;
    /** Imagens já recebidas (id da casa → textura). */
    private static final Map<String, ResourceLocation> PREVIEWS = new HashMap<>();
    private static final Map<String, int[]> PREVIEW_SIZE = new HashMap<>();
    private static final java.util.Set<String> ASKED = new java.util.HashSet<>();

    public CasasScreen(String data) {
        super(Component.literal("Casa própria"));
        String[] lines = data.split("\n");
        try {
            String[] h = lines[0].split("\t");
            emeralds = Integer.parseInt(h[0].trim());
            creative = h.length > 1 && h[1].trim().equals("1");
            book = h.length > 2 && h[2].trim().equals("1");
        } catch (RuntimeException ignored) {
            emeralds = 0;
        }
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            if (f.length < 11) continue;
            try {
                items.add(new Item(f[0], f[1], f[2], f[3], Integer.parseInt(f[4]), Integer.parseInt(f[5]), Integer.parseInt(f[6]), Integer.parseInt(f[7]), f[8], f[9], f[10], f.length > 11 ? Integer.parseInt(f[11].trim()) : 0));
                if (!styles.contains(f[2])) styles.add(f[2]);
            } catch (RuntimeException ignored) {
                // linha estragada
            }
        }
    }

    /** Chegou a imagem de uma casa (do servidor): vira textura. */
    public static void preview(String data) {
        int tab = data.indexOf('\t');
        if (tab < 0) return;
        String id = data.substring(0, tab);
        try {
            byte[] png = Base64.getDecoder().decode(data.substring(tab + 1));
            if (png.length == 0) return;
            NativeImage img = NativeImage.read(png);
            ResourceLocation tex = BoomboxMod.id("dynamic/casa_" + Integer.toHexString(id.hashCode()));
            DynamicTexture t = new DynamicTexture(img);
            Minecraft.getInstance().getTextureManager().register(tex, t);
            PREVIEWS.put(id, tex);
            PREVIEW_SIZE.put(id, new int[]{img.getWidth(), img.getHeight()});
        } catch (Exception e) {
            BoomboxMod.LOGGER.warn("Boombox: imagem da casa {} estragada: {}", id, e.toString());
        }
    }

    private List<Item> shown() {
        if (styleIdx < 0) return items;
        String st = styles.get(styleIdx);
        return items.stream().filter(i -> i.style.equals(st)).toList();
    }

    private Item current() {
        List<Item> s = shown();
        if (s.isEmpty()) return null;
        return s.get(Math.max(0, Math.min(s.size() - 1, selected)));
    }

    private int left() {
        return width / 2 - 215;
    }

    private int top() {
        return height / 2 - 112;
    }

    @Override
    protected void init() {
        clearWidgets();
        int L = left(), T = top();
        // estilo (filtro)
        addRenderableWidget(Button.builder(Component.literal("§e◀"), b -> { styleIdx = styleIdx <= -1 ? styles.size() - 1 : styleIdx - 1; scroll = 0; selected = 0; init(); })
                .bounds(L, T + 14, 16, 16).build());
        addRenderableWidget(Button.builder(Component.literal(styleIdx < 0 ? "Todas as casas" : styles.get(styleIdx)), b -> { })
                .bounds(L + 18, T + 14, 118, 16).build()).active = false;
        addRenderableWidget(Button.builder(Component.literal("§e▶"), b -> { styleIdx = styleIdx >= styles.size() - 1 ? -1 : styleIdx + 1; scroll = 0; selected = 0; init(); })
                .bounds(L + 138, T + 14, 16, 16).build());
        List<Item> s = shown();
        for (int i = 0; i < ROWS && scroll + i < s.size(); i++) {
            int k = scroll + i;
            Item it = s.get(k);
            boolean sel = k == selected;
            Button b = Button.builder(Component.literal((sel ? "§e» " : "§f") + cut(it.name, 20) + " §7" + it.size.split(" [(]")[0].replace(" ", "")), btn -> {
                selected = k;
                init();
            }).bounds(L, T + 34 + i * 18, 154, 17).build();
            addRenderableWidget(b);
        }
        addRenderableWidget(Button.builder(Component.literal("▲"), b -> { scroll = Math.max(0, scroll - ROWS); init(); }).bounds(L, T + 216, 76, 14).build());
        addRenderableWidget(Button.builder(Component.literal("▼"), b -> { if (scroll + ROWS < shown().size()) scroll += ROWS; init(); }).bounds(L + 78, T + 216, 76, 14).build());
        Item cur = current();
        if (cur != null) {
            if (!PREVIEWS.containsKey(cur.id) && ASKED.add(cur.id)) Client38.send(Casas.A_CASA_PREVIEW, cur.id);
            boolean canP = creative || emeralds >= cur.price, canS = creative || emeralds >= cur.selfPrice;
            Button bp = Button.builder(Component.literal((canP ? "§a" : "§7") + "⚒ Pedreiro (" + cur.price + (cur.fee > 0 ? " c/ taxa)" : " esm.)")), b -> {
                Client38.send(Casas.A_CASA_BUY, cur.id + "\t0");
                onClose();
            }).bounds(L + 164, T + 196, 128, 18).build();
            bp.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                    "Você paga a mão de obra e põe os materiais no barril \"Depósito da Obra\". O pedreiro limpa o terreno e levanta a casa."
                            + (cur.fee > 0 ? " Pelo livro ele cobra " + cur.fee + " esmeraldas de taxa para ir até você; falando com ele na vila não tem taxa." : ""))));
            addRenderableWidget(bp);
            Button bs = Button.builder(Component.literal((canS ? "§b" : "§7") + "▣ Eu construo (" + cur.selfPrice + ")"), b -> {
                Client38.send(Casas.A_CASA_BUY, cur.id + "\t1");
                onClose();
            }).bounds(L + 296, T + 196, 134, 18).build();
            bs.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                    "Você paga só o projeto. Aparecem blocos-guia brilhando, uma camada por vez, mostrando o bloco de cada lugar (como no Litematica).")));
            addRenderableWidget(bs);
        }
        addRenderableWidget(Button.builder(Component.literal("Fechar"), b -> onClose()).bounds(L + 330, T + 216, 100, 14).build());
    }

    private String cut(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n - 1) + "…";
    }

    @Override
    public void render(net.minecraft.client.gui.GuiGraphics __gg, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(__gg, mouseX, mouseY, partialTick);
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(__gg);
        int L = left(), T = top();
        g.fill(L - 8, T - 8, L + 438, T + 236, 0xE0201810);
        g.outline(L - 8, T - 8, 446, 244, 0xFFB08850);
        g.fill(L + 162, T + 14, L + 432, T + 120, 0xFF6FA8DC);
        g.fill(L + 162, T + 96, L + 432, T + 120, 0xFF5D9C3A);
        Item cur = current();
        if (cur != null) {
            ResourceLocation tex = PREVIEWS.get(cur.id);
            int[] sz = PREVIEW_SIZE.get(cur.id);
            if (tex != null && sz != null) {
                int w = 270, h = 106;
                double k = Math.min(w / (double) sz[0], h / (double) sz[1]);
                int dw = (int) (sz[0] * k), dh = (int) (sz[1] * k);
                g.blit(tex, L + 162 + (w - dw) / 2, T + 14 + (h - dh) / 2, 0f, 0f, dw, dh, sz[0], sz[1], sz[0], sz[1]);
            } else {
                g.centeredText(font, "§7carregando a imagem...", L + 297, T + 60, 0xFFFFFFFF);
            }
        }
        com.boombox.compat.gui.Screens.widgets(this, __gg, mouseX, mouseY, partialTick);
        g.centeredText(font, (book ? "§6§l📖 Livro de Casas §r§7— você constrói" : "§6§l⌂ Casa própria §r§7— " + Casas.PEDREIRO_NAME) + "  •  §aVocê tem " + (creative ? "∞ (criativo)" : emeralds + " esmeraldas"), width / 2, T - 2, 0xFFFFFFFF);
        if (cur == null) {
            g.text(font, "§7Nenhuma casa nesse estilo.", L + 166, T + 130, 0xFFFFFFFF, false);
            return;
        }
        int y = T + 124;
        g.text(font, "§e§l" + cur.name + " §r§7(" + cur.style + ")", L + 164, y, 0xFFFFFFFF, false);
        g.text(font, "§fTamanho " + cur.size + " • " + cur.blocks + " blocos", L + 164, y + 11, 0xFFFFFFFF, false);
        g.text(font, "§7Feita por: " + cur.credit, L + 164, y + 22, 0xFFFFFFFF, false);
        int ly = y + 34;
        for (String line : wrap("§f" + cur.about, 262)) { g.text(font, line, L + 164, ly, 0xFFFFFFFF, false); ly += 10; }
        for (String line : wrap("§bMateriais: §7" + cur.mats, 262)) { if (ly > T + 186) break; g.text(font, line, L + 164, ly, 0xFFFFFFFF, false); ly += 10; }
    }

    private List<String> wrap(String s, int w) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        String color = "";
        for (String word : s.split(" ")) {
            String test = line.length() == 0 ? word : line + " " + word;
            if (font.width(test) > w && line.length() > 0) {
                out.add(line.toString());
                int k = line.lastIndexOf("§");
                color = k >= 0 && k + 1 < line.length() ? line.substring(k, k + 2) : color;
                line = new StringBuilder(color + word);
            } else {
                line = new StringBuilder(test);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
