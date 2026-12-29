package ru.heeyyooy.modcompat.mixin;

import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.emf.EMFPlayerModelResetAccess;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/**
 * For Forcemaster, restore EMF's vanilla player-part transforms around the
 * CEM resource-pack animation pass. Reset before animation evaluation and
 * again after the render state is released so a two-handed Knuckle pose
 * cannot remain stored in the shared EMF player model.
 */
@Pseudo
@Mixin(targets = "traben.entity_model_features.models.animation.state.EMFEntityRenderState", remap = false)
public interface EMFPlayerModelResetMixin {
    @Inject(method = "activate(Z)V", at = @At("TAIL"), remap = false, require = 0)
    default void modcompat$resetPlayerCemPartsBeforePackAnimation(boolean inMount, CallbackInfo ci) {
        if (!inMount || !ModList.get().isLoaded("forcemaster_rpg")
                || DragonFlightState.isRidingBookOfDragonsDragon()) {
            return;
        }

        EMFPlayerModelResetAccess.resetPlayerParts(this);
    }

    @Inject(method = "deactivate(Z)V", at = @At("TAIL"), remap = false, require = 0)
    default void modcompat$restorePlayerCemPartsAfterPackAnimation(boolean inMount, CallbackInfo ci) {
        if (!ModList.get().isLoaded("forcemaster_rpg")
                || DragonFlightState.isRidingBookOfDragonsDragon()) {
            return;
        }

        EMFPlayerModelResetAccess.resetPlayerParts(this);
    }
}
