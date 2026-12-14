package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.DiegesisEmfAnimationCompat;

/**
 * Lets Diegesis' station puppet control the player pose when EMF is present.
 * EMF's CEM animation is paused separately while the puppet is active, so its custom model and texture remain available.
 */
@Pseudo
@Mixin(targets = "com.pockyl.diegesis.impl.client.body.OtherAnimations", remap = false)
public abstract class DiegesisOtherAnimationsMixin {

    @Shadow(remap = false)
    private static boolean takesNow(AbstractClientPlayer player) {
        throw new AssertionError();
    }

    @Shadow(remap = false)
    private static boolean takesNowExceptEmf(AbstractClientPlayer player) {
        throw new AssertionError();
    }

    @Redirect(
            method = "takesFromStation",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/pockyl/diegesis/impl/client/body/OtherAnimations;takesNow(Lnet/minecraft/client/player/AbstractClientPlayer;)Z",
                    remap = false
            ),
            remap = false
    )
    private static boolean modCompat$letStationPuppetHandleEmf(AbstractClientPlayer player) {
        if (DiegesisEmfAnimationCompat.canLetPuppetHandleEmf()) {
            // Keep every other compatibility check; only EMF is handled by the pause bridge.
            return takesNowExceptEmf(player);
        }
        return takesNow(player);
    }
}
