package com.boombox.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Leituras "com padrão" do NBT do 26.3 (getIntOr, getCompoundOrEmpty...) em cima do NBT do 1.21.1. */
public final class Nbt {
    private Nbt() {}

    public static int getIntOr(CompoundTag t, String k, int d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getInt(k) : d; }
    public static long getLongOr(CompoundTag t, String k, long d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getLong(k) : d; }
    public static float getFloatOr(CompoundTag t, String k, float d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getFloat(k) : d; }
    public static double getDoubleOr(CompoundTag t, String k, double d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getDouble(k) : d; }
    public static boolean getBooleanOr(CompoundTag t, String k, boolean d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getBoolean(k) : d; }
    public static short getShortOr(CompoundTag t, String k, short d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getShort(k) : d; }
    public static String getStringOr(CompoundTag t, String k, String d) { return t.contains(k, Tag.TAG_STRING) ? t.getString(k) : d; }
    public static CompoundTag getCompoundOrEmpty(CompoundTag t, String k) { return t.getCompound(k); }

    /** Lista de qualquer tipo (o 1.21.1 pede o tipo dos elementos; aqui vale o que estiver salvo). */
    public static ListTag getListOrEmpty(CompoundTag t, String k) {
        return t.get(k) instanceof ListTag l ? l : new ListTag();
    }

    public static int getIntOr(ListTag l, int i, int d) {
        return i >= 0 && i < l.size() && l.get(i) instanceof net.minecraft.nbt.NumericTag n ? n.getAsInt() : d;
    }

    public static double getDoubleOr(ListTag l, int i, double d) {
        return i >= 0 && i < l.size() && l.get(i) instanceof net.minecraft.nbt.NumericTag n ? n.getAsDouble() : d;
    }

    public static CompoundTag getCompoundOrEmpty(ListTag l, int i) {
        return i >= 0 && i < l.size() && l.get(i) instanceof CompoundTag c ? c : new CompoundTag();
    }

    /**
     * Estrutura salva em versão nova (26.x): a paleta usa "id"/"properties" e o texto das placas é texto puro. Converte
     * para o formato do 1.21.1 ("Name"/"Properties", texto em JSON) e baixa o DataVersion.
     */
    public static void fixNewStructure(CompoundTag tag) {
        int current = net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        if (getIntOr(tag, "DataVersion", 0) <= current) return;
        tag.putInt("DataVersion", current);
        java.util.List<ListTag> pals = new java.util.ArrayList<>();
        if (tag.contains("palette", Tag.TAG_LIST)) pals.add(tag.getList("palette", Tag.TAG_COMPOUND));
        if (tag.contains("palettes", Tag.TAG_LIST)) {
            ListTag all = tag.getList("palettes", Tag.TAG_LIST);
            for (int i = 0; i < all.size(); i++) pals.add(all.getList(i));
        }
        for (ListTag pal : pals) {
            for (int i = 0; i < pal.size(); i++) {
                CompoundTag st = pal.getCompound(i);
                if (!st.contains("Name") && st.contains("id")) st.putString("Name", st.getString("id"));
                if (!st.contains("Properties") && st.contains("properties")) st.put("Properties", st.get("properties"));
                st.remove("id");
                st.remove("properties");
            }
        }
        ListTag blocks = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag be = blocks.getCompound(i).getCompound("nbt");
            for (String side : new String[]{"front_text", "back_text"}) {
                if (!be.contains(side)) continue;
                ListTag msgs = be.getCompound(side).getList("messages", Tag.TAG_STRING);
                for (int j = 0; j < msgs.size(); j++) {
                    String m = msgs.getString(j);
                    if (!m.startsWith("{") && !m.startsWith("\"") && !m.startsWith("[")) {
                        msgs.set(j, net.minecraft.nbt.StringTag.valueOf(net.minecraft.network.chat.Component.Serializer.toJson(
                                net.minecraft.network.chat.Component.literal(m), net.minecraft.core.RegistryAccess.EMPTY)));
                    }
                }
            }
        }
    }
}
