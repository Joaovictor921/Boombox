package com.boombox.compat.fabric;

import com.boombox.compat.gui.GuiGraphicsExtractor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Guarda os elementos de HUD; entram no RegisterGuiLayersEvent (ver FabricBridgeClient). */
public final class HudElementRegistry {
    public interface HudElement { void render(GuiGraphicsExtractor g, DeltaTracker delta); }
    public record Entry(ResourceLocation id, HudElement element, boolean first) {}

    public static final List<Entry> PENDING = new ArrayList<>();

    private HudElementRegistry() {}

    public static void addFirst(ResourceLocation id, HudElement e) { PENDING.add(new Entry(id, e, true)); }
    public static void addLast(ResourceLocation id, HudElement e) { PENDING.add(new Entry(id, e, false)); }
}
