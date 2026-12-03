package com.boombox.compat;

import com.mojang.serialization.Codec;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

/** Imita o ValueOutput do 26.3 por cima de um CompoundTag. */
public final class ValueOutput {
    private final CompoundTag tag;
    private final HolderLookup.Provider lookup;

    public ValueOutput(CompoundTag tag, HolderLookup.Provider lookup) {
        this.tag = tag;
        this.lookup = lookup;
    }

    public CompoundTag tag() { return tag; }
    public HolderLookup.Provider lookup() { return lookup; }

    private com.mojang.serialization.DynamicOps<Tag> ops() {
        return lookup == null ? NbtOps.INSTANCE : lookup.createSerializationContext(NbtOps.INSTANCE);
    }

    public <T> void store(String key, Codec<T> codec, T value) {
        codec.encodeStart(ops(), value).result().ifPresent(t -> tag.put(key, t));
    }

    public <T> void storeNullable(String key, Codec<T> codec, T value) {
        if (value != null) store(key, codec, value);
    }

    public void putBoolean(String k, boolean v) { tag.putBoolean(k, v); }
    public void putByte(String k, byte v) { tag.putByte(k, v); }
    public void putShort(String k, short v) { tag.putShort(k, v); }
    public void putInt(String k, int v) { tag.putInt(k, v); }
    public void putLong(String k, long v) { tag.putLong(k, v); }
    public void putFloat(String k, float v) { tag.putFloat(k, v); }
    public void putDouble(String k, double v) { tag.putDouble(k, v); }
    public void putString(String k, String v) { tag.putString(k, v); }
    public void putIntArray(String k, int[] v) { tag.putIntArray(k, v); }
    public void discard(String k) { tag.remove(k); }
    public boolean isEmpty() { return tag.isEmpty(); }

    public ValueOutput child(String key) {
        CompoundTag c = new CompoundTag();
        tag.put(key, c);
        return new ValueOutput(c, lookup);
    }
}
