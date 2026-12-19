package ru.heeyyooy.modcompat.compat.emf;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * Reflection bridge to EMF's player-part reset API.
 *
 * This class intentionally lives outside the Mixin package: Mixin classes must
 * not directly reference helper classes nested inside, or otherwise owned by,
 * their configured Mixin package.
 */
public final class EMFPlayerModelResetAccess {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile boolean initialized;
    private static volatile boolean failureLogged;

    private static Method emfEntityMethod;
    private static Method typeStringMethod;
    private static Method getManagerMethod;
    private static Field rootsField;
    private static Method resetRootMethod;

    private EMFPlayerModelResetAccess() {
    }

    public static void resetPlayerParts(Object state) {
        if (failureLogged) {
            return;
        }

        try {
            initialize();

            Object entity = emfEntityMethod.invoke(state);
            if (!(entity instanceof Player)) {
                return;
            }

            Object typeStringValue = typeStringMethod.invoke(state);
            if (!(typeStringValue instanceof String typeString)) {
                return;
            }

            Object manager = getManagerMethod.invoke(null);
            Object rootsObject = rootsField.get(manager);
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

                Method resetMethod = resetRootMethod;
                if (resetMethod == null || !resetMethod.getDeclaringClass().isInstance(root)) {
                    resetMethod = root.getClass().getMethod("resetVanillaPartsToDefaults");
                    resetRootMethod = resetMethod;
                }
                resetMethod.invoke(root);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            logFailure(exception);
        }
    }

    private static void initialize() throws ReflectiveOperationException {
        if (initialized) {
            return;
        }

        synchronized (EMFPlayerModelResetAccess.class) {
            if (initialized) {
                return;
            }

            Class<?> stateClass = Class.forName(
                    "traben.entity_model_features.models.animation.state.EMFEntityRenderState");
            Class<?> managerClass = Class.forName("traben.entity_model_features.EMFManager");

            emfEntityMethod = stateClass.getMethod("emfEntity");
            typeStringMethod = stateClass.getMethod("typeString");
            getManagerMethod = managerClass.getMethod("getInstance");
            rootsField = managerClass.getField("rootPartsPerEntityTypeForVariation");
            initialized = true;
        }
    }

    private static void logFailure(Throwable exception) {
        if (failureLogged) {
            return;
        }

        synchronized (EMFPlayerModelResetAccess.class) {
            if (failureLogged) {
                return;
            }

            failureLogged = true;
            LOGGER.warn(
                    "[Mod Compat] Could not reset EMF player CEM parts before Forcemaster animation rendering; leaving EMF behavior unchanged.",
                    exception
            );
        }
    }
}
