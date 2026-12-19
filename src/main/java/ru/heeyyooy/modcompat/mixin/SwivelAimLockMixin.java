package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Locks the local player model to the Orbit Camera aim during held spell and attack inputs.
 * Also aligns immediately before a normal entity attack so the sword swing uses camera aim.
 */
@Mixin(LocalPlayer.class)
public abstract class SwivelAimLockMixin {
    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void modcompat$keepFacingOrbitAimWhileInputHeld(CallbackInfo ci) {
        SwivelAimBridge.tickAimLock((Entity) (Object) this);
    }

    @Inject(
            method = "attack(Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$alignBeforeEntityAttack(Entity target, CallbackInfo ci) {
        SwivelAimBridge.alignPlayerToOrbitAim((Entity) (Object) this);
    }
}
