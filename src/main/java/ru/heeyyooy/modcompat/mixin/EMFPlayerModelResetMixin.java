package ru.heeyyooy.modcompat.mixin;

import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.emf.EMFPlayerModelResetAccess;

/**
 * For Forcemaster, restore EMF's vanilla player-part transforms immediately
 * before the CEM resource-pack animation is applied.
 */
@Pseudo
@Mixin(targets = "traben.entity_model_features.models.animation.state.EMFEntityRenderState", remap = false)
public interface EMFPlayerModelResetMixin {
    @Inject(method = "activate(Z)V", at = @At("TAIL"), remap = false, require = 0)
    default void modcompat$resetPlayerCemPartsBeforePackAnimation(boolean inMount, CallbackInfo ci) {
        if (!inMount || !ModList.get().isLoaded("forcemaster_rpg")) {
            return;
        }

        EMFPlayerModelResetAccess.resetPlayerParts(this);
    }
}
