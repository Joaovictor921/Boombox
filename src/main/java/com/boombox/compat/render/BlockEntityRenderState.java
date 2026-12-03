package com.boombox.compat.render;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class BlockEntityRenderState {
    public BlockPos blockPos = BlockPos.ZERO;
    public BlockEntityType<?> blockEntityType;
    public int lightCoords;
    public CrumblingOverlay breakProgress;
}
