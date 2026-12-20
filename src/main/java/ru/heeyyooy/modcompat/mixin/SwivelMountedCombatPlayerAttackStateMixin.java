package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.MountedHorseCombatState;

/** Starts the shared horse-heading state when an entity attack is processed. */
@Mixin(Player.class)
public abstract class SwivelMountedCombatPlayerAttackStateMixin {
    @Inject(
            method = "attack(Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$beginMountedCombatState(Entity target, CallbackInfo ci) {
        MountedHorseCombatState.begin((Player) (Object) this, 8);
    }
}
