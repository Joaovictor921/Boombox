package com.boombox.mixin.client;

import com.boombox.client.ClientBoomboxManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.animal.Parrot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Papagaio dança com caixa tocando perto (como com a jukebox). */
@Mixin(Parrot.class)
public abstract class ParrotMixin {
    @Shadow private boolean partyParrot;

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void resenhacraft$dance(CallbackInfo ci) {
        Parrot self = (Parrot) (Object) this;
        if (!self.level().isClientSide() || self.isPassenger()) return;
        if (ClientBoomboxManager.playingNear(Minecraft.getInstance(), self.position(), 6.0) != null) partyParrot = true;
    }
}
