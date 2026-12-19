package ru.heeyyooy.modcompat.mixin;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * EMF keeps CEM player-part poses between renders so resource-pack animations can
 * smooth their movement. If PlayerAnimator sends a non-finite value (for example
 * the 0/0 fade-in produced by a Spell Engine skill with beginTick == 0), that value
 * can remain in the EMF model after the skill ends.
 *
 * EMF already exposes the same "reset vanilla player parts" operation internally.
 * Run it for the active player's CEM roots before the pack animates them, regardless
 * of the user's resetPlayerModelEachRender_v2 setting. Keep this limited to
 * Forcemaster so unrelated player animation/resource-pack combinations are untouched.
 */
@Pseudo
@Mixin(targets = "traben.entity_model_features.models.animation.state.EMFEntityRenderState", remap = false)
public interface EMFPlayerModelResetMixin {
    @Unique
    Logger modcompat$LOGGER = LogUtils.getLogger();

    @Unique
    boolean modcompat$resetAccessInitialized = false;

    @Unique
    boolean modcompat$resetAccessFailed = false;

    @Unique
    Method modcompat$emfEntityMethod = null;

    @Unique
    Method modcompat$typeStringMethod = null;

    @Unique
    Method modcompat$getManagerMethod = null;

    @Unique
    Field modcompat$rootsField = null;

    @Unique
    Method modcompat$resetRootMethod = null;

    @Inject(method = "activate(Z)V", at = @At("TAIL"), remap = false, require = 0)
    default void modcompat$resetPlayerCemPartsBeforePackAnimation(boolean inMount, CallbackInfo ci) {
        if (!inMount || !ModList.get().isLoaded("forcemaster_rpg")) {
            return;
        }

        try {
            Object state = this;
            modcompat$initializeResetAccess(state);
            if (modcompat$resetAccessFailed) {
                return;
            }

            Object entity = modcompat$emfEntityMethod.invoke(state);
            if (!(entity instanceof Player)) {
                return;
            }

            Object typeStringValue = modcompat$typeStringMethod.invoke(state);
            if (!(typeStringValue instanceof String typeString)) {
                return;
            }

            Object manager = modcompat$getManagerMethod.invoke(null);
            Object rootsObject = modcompat$rootsField.get(manager);
            if (!(rootsObject instanceof Map<?, ?> rootsByType)) {
                return;
            }

            Object roots = rootsByType.get(typeString);
            if (!(roots instanceof Iterable<?> iterable)) {
                return;
            }

            for (Object root : iterable) {
                if (root != null) {
                    modcompat$resetRootMethod.invoke(root);
                }
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            if (!modcompat$resetAccessFailed) {
                modcompat$resetAccessFailed = true;
                modcompat$LOGGER.warn("[Mod Compat] Could not reset EMF player CEM parts before Forcemaster animation rendering; leaving EMF behavior unchanged.", exception);
            }
        }
    }

    @Unique
    private void modcompat$initializeResetAccess(Object state) throws ReflectiveOperationException {
        if (modcompat$resetAccessInitialized) {
            return;
        }

        synchronized (EMFPlayerModelResetMixin.class) {
            if (modcompat$resetAccessInitialized || modcompat$resetAccessFailed) {
                return;
            }

            Class<?> stateClass = Class.forName(
                    "traben.entity_model_features.models.animation.state.EMFEntityRenderState");
            Class<?> managerClass = Class.forName("traben.entity_model_features.EMFManager");

            modcompat$emfEntityMethod = stateClass.getMethod("emfEntity");
            modcompat$typeStringMethod = stateClass.getMethod("typeString");
            modcompat$getManagerMethod = managerClass.getMethod("getInstance");
            modcompat$rootsField = managerClass.getField("rootPartsPerEntityTypeForVariation");

            Object manager = modcompat$getManagerMethod.invoke(null);
            Object rootsObject = modcompat$rootsField.get(manager);
            if (rootsObject instanceof Map<?, ?> rootsByType) {
                for (Object roots : rootsByType.values()) {
                    if (roots instanceof Iterable<?> iterable) {
                        for (Object root : iterable) {
                            if (root != null) {
                                modcompat$resetRootMethod = root.getClass().getMethod("resetVanillaPartsToDefaults");
                                break;
                            }
                        }
                    }
                    if (modcompat$resetRootMethod != null) {
                        break;
                    }
                }
            }

            if (modcompat$resetRootMethod == null) {
                // The EMF model may not have loaded yet. Resolve the reset method lazily
                // from the first player's roots instead of treating this as a hard failure.
                modcompat$resetRootMethod = null;
            }

            modcompat$resetAccessInitialized = true;
        }
    }
}
