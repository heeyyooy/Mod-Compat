package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Better Combat schedules the slash trail after the swing begins. Its particle utility reads
 * the player's body rotation at spawn time, which is intentionally still the horse heading
 * during first-person Swivel Free Look. Redirect those reads to the active Orbit camera aim.
 */
@Pseudo
@Mixin(targets = "net.bettercombat.client.particle.SlashParticleUtil", remap = false)
public abstract class BetterCombatMountedTrailAimMixin {
    @Redirect(
            method = "spawnParticles(Lnet/minecraft/client/player/AbstractClientPlayer;ZFLjava/util/List;Lnet/bettercombat/api/fx/TrailAppearance;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/AbstractClientPlayer;getYRot()F",
                    remap = false
            ),
            remap = false,
            require = 0
    )
    private static float modcompat$useMountedOrbitYaw(AbstractClientPlayer player) {
        return SwivelAimBridge.betterCombatMountedTrailYaw(player, player.getYRot());
    }

    @Redirect(
            method = "spawnParticles(Lnet/minecraft/client/player/AbstractClientPlayer;ZFLjava/util/List;Lnet/bettercombat/api/fx/TrailAppearance;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/AbstractClientPlayer;getXRot()F",
                    remap = false
            ),
            remap = false,
            require = 0
    )
    private static float modcompat$useMountedOrbitPitch(AbstractClientPlayer player) {
        return SwivelAimBridge.betterCombatMountedTrailPitch(player, player.getXRot());
    }
}
