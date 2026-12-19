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
    class ResetAccess {
        static final Logger LOGGER = LogUtils.getLogger();
        static boolean initialized;
        static boolean failureLogged;
        static Method emfEntityMethod;
        static Method typeStringMethod;
        static Method getManagerMethod;
        static Field rootsField;
        static Method resetRootMethod;
    }

    @Inject(method = "activate(Z)V", at = @At("TAIL"), remap = false, require = 0)
    default void modcompat$resetPlayerCemPartsBeforePackAnimation(boolean inMount, CallbackInfo ci) {
        if (!inMount || !ModList.get().isLoaded("forcemaster_rpg")) {
            return;
        }

        try {
            Object state = this;
            modcompat$initializeResetAccess();
            if (ResetAccess.failureLogged) {
                return;
            }

            Object entity = ResetAccess.emfEntityMethod.invoke(state);
            if (!(entity instanceof Player)) {
                return;
            }

            Object typeStringValue = ResetAccess.typeStringMethod.invoke(state);
            if (!(typeStringValue instanceof String typeString)) {
                return;
            }

            Object manager = ResetAccess.getManagerMethod.invoke(null);
            Object rootsObject = ResetAccess.rootsField.get(manager);
            if (!(rootsObject instanceof Map<?, ?> rootsByType)) {
                return;
            }

            Object roots = rootsByType.get(typeString);
            if (!(roots instanceof Iterable<?> iterable)) {
                return;
            }

            for (Object root : iterable) {
                if (root == null) {
                    continue;
                }

                Method resetMethod = ResetAccess.resetRootMethod;
                if (resetMethod == null || !resetMethod.getDeclaringClass().isInstance(root)) {
                    resetMethod = root.getClass().getMethod("resetVanillaPartsToDefaults");
                    ResetAccess.resetRootMethod = resetMethod;
                }
                resetMethod.invoke(root);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            if (!ResetAccess.failureLogged) {
                ResetAccess.failureLogged = true;
                ResetAccess.LOGGER.warn("[Mod Compat] Could not reset EMF player CEM parts before Forcemaster animation rendering; leaving EMF behavior unchanged.", exception);
            }
        }
    }

    @Unique
    private static void modcompat$initializeResetAccess() throws ReflectiveOperationException {
        if (ResetAccess.initialized || ResetAccess.failureLogged) {
            return;
        }

        synchronized (ResetAccess.class) {
            if (ResetAccess.initialized || ResetAccess.failureLogged) {
                return;
            }

            Class<?> stateClass = Class.forName(
                    "traben.entity_model_features.models.animation.state.EMFEntityRenderState");
            Class<?> managerClass = Class.forName("traben.entity_model_features.EMFManager");

            ResetAccess.emfEntityMethod = stateClass.getMethod("emfEntity");
            ResetAccess.typeStringMethod = stateClass.getMethod("typeString");
            ResetAccess.getManagerMethod = managerClass.getMethod("getInstance");
            ResetAccess.rootsField = managerClass.getField("rootPartsPerEntityTypeForVariation");
            ResetAccess.initialized = true;
        }
    }
}
