package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * MultiPlayerGameMode sends ServerboundInteractPacket before invoking Player.attack.
 * Capture Orbit aim here, before the attack packet is queued, so Connection can send the
 * temporary aim rotation and restore the horse heading around the server-side attack.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class SwivelMountedGameModeAttackMixin {
    @Inject(
            method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$captureMountedAimBeforeAttackPacket(
            Player player,
            Entity target,
            CallbackInfo ci
    ) {
        if (player == Minecraft.getInstance().player
                && SwivelAimBridge.isMountedOnHorse(player)) {
            SwivelAimBridge.logAttackTarget("GAME_MODE_ATTACK", player, target);
            SwivelAimBridge.alignPlayerToMountedCombatAim(player);
            SwivelAimBridge.logAttackTarget("GAME_MODE_ATTACK_AFTER_ALIGN", player, target);
        }
    }
}
