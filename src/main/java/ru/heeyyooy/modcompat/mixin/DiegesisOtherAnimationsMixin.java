package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;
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

    @Invoker(value = "emfPlayerModel", remap = false)
    private static boolean modCompat$invokeEmfPlayerModel() {
        throw new AssertionError();
    }

    @Redirect(
            method = "takesNow",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/pockyl/diegesis/impl/client/body/OtherAnimations;emfPlayerModel()Z",
                    remap = false
            ),
            remap = false
    )
    private static boolean modCompat$letStationPuppetHandleEmf() {
        if (DiegesisEmfAnimationCompat.canLetPuppetHandleEmf()) {
            // Diegesis should not yield its station puppet to EMF: the compatibility bridge pauses only EMF's player animation.
            return false;
        }
        // Preserve Diegesis' original check whenever the compatibility conditions are not met.
        return modCompat$invokeEmfPlayerModel();
    }
}
