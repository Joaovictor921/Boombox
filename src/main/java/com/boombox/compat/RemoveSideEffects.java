package com.boombox.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Como no 26.3: o bloco-entidade é avisado antes de sumir (ver BlockBehaviourMixin), para soltar o que guarda. */
public interface RemoveSideEffects {
    void preRemoveSideEffects(BlockPos pos, BlockState state);
}
