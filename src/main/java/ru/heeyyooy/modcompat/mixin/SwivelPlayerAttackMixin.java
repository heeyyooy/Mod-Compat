package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/** Starts the mounted independent-aim state and aligns the actual attack rotation before the hit. */
@Mixin(value = Player.class, priority = 2000)
public abstract class SwivelPlayerAttackMixin {
    @Inject(
            method = "attack(Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$alignBeforeEntityAttack(Entity target, CallbackInfo ci) {
        Entity player = (Entity) (Object) this;
        if (SwivelAimBridge.isMountedOnHorse(player)) {
            SwivelAimBridge.logAttackTarget("PLAYER_ATTACK_BEFORE_AIM", player, target);
            SwivelAimBridge.beginMountedAttackExecution(player);
            SwivelAimBridge.logAttackTarget("PLAYER_ATTACK_WITH_AIM", player, target);
        } else {
            SwivelAimBridge.alignPlayerToMountedCombatAim(player);
        }
    }

    @Inject(
            method = "attack(Lnet/minecraft/world/entity/Entity;)V",
            at = @At("TAIL"),
            require = 0
    )
    private void modcompat$restoreMountedSteeringRotation(Entity target, CallbackInfo ci) {
        Entity player = (Entity) (Object) this;
        SwivelAimBridge.logAttackTarget("PLAYER_ATTACK_BEFORE_RESTORE", player, target);
        SwivelAimBridge.endMountedAttackExecution(player);
        SwivelAimBridge.logAttackTarget("PLAYER_ATTACK_AFTER_RESTORE", player, target);
    }
}
