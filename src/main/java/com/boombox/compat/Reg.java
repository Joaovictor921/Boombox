package com.boombox.compat;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.Collection;

public final class Reg {
    private Reg() {}

    public static <T extends BlockEntity> BlockEntityType<T> beType(BlockEntityType.BlockEntitySupplier<T> make, Collection<Block> blocks) {
        return BlockEntityType.Builder.of(make, blocks.toArray(Block[]::new)).build(null);
    }

    public static <T extends BlockEntity> BlockEntityType<T> beType(BlockEntityType.BlockEntitySupplier<T> make, Block... blocks) {
        return BlockEntityType.Builder.of(make, blocks).build(null);
    }
}
