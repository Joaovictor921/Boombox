package com.boombox.compat;

import com.mojang.serialization.Codec;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import java.util.Optional;

/** Imita o ValueInput do 26.3 por cima de um CompoundTag (1.21.1 ainda salva direto em NBT). */
public final class ValueInput {
    private final CompoundTag tag;
    private final HolderLookup.Provider lookup;

    public ValueInput(CompoundTag tag, HolderLookup.Provider lookup) {
        this.tag = tag;
        this.lookup = lookup;
    }

    public CompoundTag tag() { return tag; }
    public HolderLookup.Provider lookup() { return lookup; }

    private com.mojang.serialization.DynamicOps<Tag> ops() {
        return lookup == null ? NbtOps.INSTANCE : lookup.createSerializationContext(NbtOps.INSTANCE);
    }

    public <T> Optional<T> read(String key, Codec<T> codec) {
        Tag t = tag.get(key);
        if (t == null) return Optional.empty();
        return codec.parse(ops(), t).result();
    }

    public Optional<ValueInput> child(String key) {
        return tag.contains(key, Tag.TAG_COMPOUND) ? Optional.of(new ValueInput(tag.getCompound(key), lookup)) : Optional.empty();
    }

    public ValueInput childOrEmpty(String key) {
        return new ValueInput(tag.getCompound(key), lookup);
    }

    public boolean getBooleanOr(String k, boolean d) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? tag.getBoolean(k) : d; }
    public byte getByteOr(String k, byte d) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? tag.getByte(k) : d; }
    public int getShortOr(String k, short d) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? tag.getShort(k) : d; }
    public int getIntOr(String k, int d) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? tag.getInt(k) : d; }
    public Optional<Integer> getInt(String k) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? Optional.of(tag.getInt(k)) : Optional.empty(); }
    public long getLongOr(String k, long d) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? tag.getLong(k) : d; }
    public Optional<Long> getLong(String k) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? Optional.of(tag.getLong(k)) : Optional.empty(); }
    public float getFloatOr(String k, float d) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? tag.getFloat(k) : d; }
    public double getDoubleOr(String k, double d) { return tag.contains(k, Tag.TAG_ANY_NUMERIC) ? tag.getDouble(k) : d; }
    public Optional<String> getString(String k) { return tag.contains(k, Tag.TAG_STRING) ? Optional.of(tag.getString(k)) : Optional.empty(); }
    public String getStringOr(String k, String d) { return tag.contains(k, Tag.TAG_STRING) ? tag.getString(k) : d; }
    public Optional<int[]> getIntArray(String k) { return tag.contains(k, Tag.TAG_INT_ARRAY) ? Optional.of(tag.getIntArray(k)) : Optional.empty(); }
}
