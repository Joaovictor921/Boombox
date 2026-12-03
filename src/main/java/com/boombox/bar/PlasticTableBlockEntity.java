package com.boombox.bar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.boombox.compat.ValueInput;
import com.boombox.compat.ValueOutput;

/** O que está em cima da mesa (até 4 coisas, uma em cada canto). Quebrar a mesa derruba tudo. */
public class PlasticTableBlockEntity extends BlockEntity implements com.boombox.compat.RemoveSideEffects {
    public final NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);

    public PlasticTableBlockEntity(BlockPos pos, BlockState state) {
        super(BarBlocks.TABLE_BE, pos, state);
    }

    public boolean put(ItemStack stack) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isEmpty()) {
                items.set(i, stack);
                changed();
                return true;
            }
        }
        return false;
    }

    public ItemStack take() {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (!items.get(i).isEmpty()) {
                ItemStack s = items.get(i);
                items.set(i, ItemStack.EMPTY);
                changed();
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null) Containers.dropContents(level, pos, items);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag __tag, net.minecraft.core.HolderLookup.Provider __reg) {
        com.boombox.compat.ValueInput in = new com.boombox.compat.ValueInput(__tag, __reg);
        super.loadAdditional(__tag, __reg);
        for (int i = 0; i < items.size(); i++) items.set(i, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(in.tag(), items, in.lookup());
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag __tag, net.minecraft.core.HolderLookup.Provider __reg) {
        com.boombox.compat.ValueOutput out = new com.boombox.compat.ValueOutput(__tag, __reg);
        super.saveAdditional(__tag, __reg);
        ContainerHelper.saveAllItems(out.tag(), items, true, out.lookup());
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }
}
