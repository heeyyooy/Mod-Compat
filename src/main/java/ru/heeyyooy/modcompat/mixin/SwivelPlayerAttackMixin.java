package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/** Aligns the local player with the Orbit Camera immediately before a normal entity attack. */
@Mixin(value = Player.class, priority = 2000)
public abstract class SwivelPlayerAttackMixin {
    @Inject(
            method = "attack(Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$alignBeforeEntityAttack(Entity target, CallbackInfo ci) {
        Entity player = (Entity) (Object) this;
        if (!SwivelAimBridge.isMountedOnHorse(player)) {
            SwivelAimBridge.alignPlayerToOrbitAim(player);
        }
    }
}
