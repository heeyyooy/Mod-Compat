package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Makes Irons' Artifice 1.2.0 use the rendered first-person Free Look direction for mounted shots.
 * InputHandler.tryFire uses getLookAngle() both for the local shot calculation and for the
 * ServerboundFireGunPacket, so redirecting both call sites also covers scoped firing.
 */
@Pseudo
@Mixin(targets = "io.redspace.irons_artifice.client.InputHandler", remap = false)
public abstract class IronsArtificeMountedAimMixin {
    private static final String TRY_FIRE =
            "tryFire(Lio/redspace/irons_artifice/gun/ShotProfile;"
                    + "Lnet/minecraft/client/player/LocalPlayer;)V";

    @Redirect(
            method = TRY_FIRE,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;getLookAngle()Lnet/minecraft/world/phys/Vec3;",
                    ordinal = 0,
                    remap = true),
            remap = false,
            require = 0
    )
    private static Vec3 modcompat$useCameraAimForMountedGunCalculation(LocalPlayer player) {
        return SwivelAimBridge.ironsArtificeShotDirection(player, player.getLookAngle());
    }

    @Redirect(
            method = TRY_FIRE,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;getLookAngle()Lnet/minecraft/world/phys/Vec3;",
                    ordinal = 1,
                    remap = true),
            remap = false,
            require = 0
    )
    private static Vec3 modcompat$useCameraAimForMountedGunPacket(LocalPlayer player) {
        return SwivelAimBridge.ironsArtificeShotDirection(player, player.getLookAngle());
    }
}
