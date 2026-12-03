package com.boombox.mixin.client;

import com.boombox.client.PoolClient;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sinuca: enquanto mira, o jogador não anda (só agachar continua valendo). */
@Mixin(KeyboardInput.class)
public abstract class PoolInputMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void resenhacraft$freeze(boolean sneaking, float sneakSpeed, CallbackInfo ci) {
        if (!PoolClient.active()) return;
        up = down = left = right = jumping = false;
        forwardImpulse = 0f;
        leftImpulse = 0f;
    }
}
