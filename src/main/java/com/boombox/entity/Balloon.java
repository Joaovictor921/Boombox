package com.boombox.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import com.boombox.compat.ValueInput;
import com.boombox.compat.ValueOutput;

/** Balão de festa de aniversário: fica amarrado (balançando) e some quando a festa acaba. Dá para estourar. */
public class Balloon extends Entity {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(Balloon.class, EntityDataSerializers.INT);
    private static final int[] COLORS = {0xFFE83040, 0xFFF0D020, 0xFF3070F0, 0xFF30C060, 0xFFE060C0, 0xFFF08020, 0xFFFFFFFF};
    /** Ticks até sumir (só no servidor). */
    public int life = 20 * 60 * 3;

    public Balloon(EntityType<? extends Balloon> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public int color() {
        return entityData.get(COLOR);
    }

    public void randomColor() {
        entityData.set(COLOR, COLORS[random.nextInt(COLORS.length)]);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOR, COLORS[0]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && --life <= 0) discard();
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!(this.level() instanceof ServerLevel level)) return false;
        // ploc!
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1.6, getZ(), 6, 0.2, 0.2, 0.2, 0.02);
        playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 0.6f, 1.8f);
        discard();
        return true;
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag __tag) {
        com.boombox.compat.ValueInput in = new com.boombox.compat.ValueInput(__tag, this.level().registryAccess());
        entityData.set(COLOR, in.getIntOr("Color", COLORS[0]));
        life = in.getIntOr("Life", 0);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag __tag) {
        com.boombox.compat.ValueOutput out = new com.boombox.compat.ValueOutput(__tag, this.level().registryAccess());
        out.putInt("Color", color());
        out.putInt("Life", life);
    }
}
