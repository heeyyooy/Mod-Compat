package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Function;

/**
 * Coordinates Spell Engine's PlayerAnimator release animations with EMF's CEM player animations.
 *
 * RPG Series weapon skills such as Swift Strikes and Cleave play their pose through Spell Engine's
 * releaseAnimation layer. A player resource pack can animate the same model parts through EMF at
 * the same time, causing the two poses to fight. EMF's pause-condition API lets PlayerAnimator own
 * the pose while that release layer is active, then automatically resumes CEM animation afterward.
 *
 * Both mods remain optional; reflection keeps their classes out of Mod Compat's hard dependencies.
 */
public final class RpgSeriesEmfAnimationCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile boolean registrationAttempted;
    private static volatile boolean accessLookupComplete;
    private static volatile boolean accessWarningLogged;

    private static Field releaseAnimationField;
    private static Field animationBaseField;
    private static Method animationIsActive;

    private RpgSeriesEmfAnimationCompat() {
    }

    /**
     * Registers one EMF callback when both mods are present.
     * EMF evaluates the callback for each entity whose CEM animation is about to run.
     */
    public static void register() {
        if (registrationAttempted) {
            return;
        }
        registrationAttempted = true;

        if (!ModList.get().isLoaded("entity_model_features")
                || !ModList.get().isLoaded("spell_engine")) {
            return;
        }

        try {
            ClassLoader loader = RpgSeriesEmfAnimationCompat.class.getClassLoader();
            Class<?> api = Class.forName(
                    "traben.entity_model_features.EMFAnimationApi", false, loader);
            Method registerPauseCondition = api.getMethod("registerPauseCondition", Function.class);

            Function<Object, Boolean> pauseCondition =
                    RpgSeriesEmfAnimationCompat::shouldPauseCemAnimation;
            Object result = registerPauseCondition.invoke(null, pauseCondition);

            if (Boolean.TRUE.equals(result)) {
                LOGGER.info("[Mod Compat] Registered Spell Engine / EMF player-animation coordination.");
            } else {
                LOGGER.warn("[Mod Compat] EMF rejected the Spell Engine player-animation pause condition.");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            LOGGER.warn(
                    "[Mod Compat] Could not register the Spell Engine / EMF animation compatibility; "
                            + "their player animations will keep their default behavior.",
                    exception
            );
        }
    }

    private static boolean shouldPauseCemAnimation(Object emfEntity) {
        return emfEntity instanceof Player player && isReleaseAnimationActive(player);
    }

    /**
     * Spell Engine adds this field to AbstractClientPlayerEntity through its client mixin.
     * The RELEASE stack is used by RPG Series weapon attacks as well as other release-stage skills.
     */
    private static boolean isReleaseAnimationActive(Player player) {
        if (!resolveAnimationAccess(player.getClass())) {
            return false;
        }

        try {
            Object animationSubStack = releaseAnimationField.get(player);
            if (animationSubStack == null) {
                return false;
            }

            Object baseLayer = animationBaseField.get(animationSubStack);
            return baseLayer != null && Boolean.TRUE.equals(animationIsActive.invoke(baseLayer));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnAccessFailure(exception);
            return false;
        }
    }

    private static boolean resolveAnimationAccess(Class<?> playerClass) {
        if (accessLookupComplete) {
            return releaseAnimationField != null
                    && animationBaseField != null
                    && animationIsActive != null;
        }

        synchronized (RpgSeriesEmfAnimationCompat.class) {
            if (accessLookupComplete) {
                return releaseAnimationField != null
                        && animationBaseField != null
                        && animationIsActive != null;
            }

            try {
                releaseAnimationField = findField(playerClass, "releaseAnimation");
                if (releaseAnimationField == null) {
                    throw new NoSuchFieldException("Spell Engine releaseAnimation field");
                }

                animationBaseField = findField(releaseAnimationField.getType(), "base");
                if (animationBaseField == null) {
                    throw new NoSuchFieldException("Spell Engine AnimationSubStack.base field");
                }

                animationIsActive = animationBaseField.getType().getMethod("isActive");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                warnAccessFailure(exception);
            } finally {
                accessLookupComplete = true;
            }
        }

        return releaseAnimationField != null
                && animationBaseField != null
                && animationIsActive != null;
    }

    private static Field findField(Class<?> type, String fieldName) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Continue through the target's superclass chain.
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + fieldName);
    }

    private static void warnAccessFailure(Throwable exception) {
        if (!accessWarningLogged) {
            accessWarningLogged = true;
            LOGGER.warn(
                    "[Mod Compat] Could not inspect Spell Engine's RELEASE animation layer; "
                            + "EMF player animations will not be paused for weapon skills.",
                    exception
            );
        }
    }
}
