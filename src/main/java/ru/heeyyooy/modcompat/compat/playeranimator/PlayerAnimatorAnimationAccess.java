package ru.heeyyooy.modcompat.compat.playeranimator;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * Optional reflective bridge used to avoid changing PlayerModel while
 * PlayerAnimator is still applying an active animation.
 */
public final class PlayerAnimatorAnimationAccess {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile boolean initialized;
    private static volatile boolean failed;
    private static boolean failureLogged;
    private static Method getAnimationMethod;
    private static Method isActiveMethod;

    private PlayerAnimatorAnimationAccess() {
    }

    /**
     * Returns true while PlayerAnimator owns the current pose. On reflection
     * failure, fail safe and treat the animation as active to avoid snapping
     * a live animation back to its vanilla pose.
     */
    public static boolean isAnimationActive(Object player) {
        if (!ModList.get().isLoaded("playeranimator")) {
            return false;
        }
        if (failed) {
            return true;
        }

        try {
            initialize();
            Object animation = getAnimationMethod.invoke(player);
            return animation != null && Boolean.TRUE.equals(isActiveMethod.invoke(animation));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            logFailure(exception);
            return true;
        }
    }

    private static void initialize() throws ReflectiveOperationException {
        if (initialized) {
            return;
        }

        synchronized (PlayerAnimatorAnimationAccess.class) {
            if (initialized) {
                return;
            }

            Class<?> animatedPlayerClass = Class.forName("dev.kosmx.playerAnim.impl.IAnimatedPlayer");
            Class<?> animationApplierClass = Class.forName(
                    "dev.kosmx.playerAnim.impl.animation.AnimationApplier"
            );

            getAnimationMethod = animatedPlayerClass.getMethod("playerAnimator_getAnimation");
            isActiveMethod = animationApplierClass.getMethod("isActive");
            initialized = true;
        }
    }

    private static void logFailure(Throwable exception) {
        if (failureLogged) {
            return;
        }

        synchronized (PlayerAnimatorAnimationAccess.class) {
            if (failureLogged) {
                return;
            }

            failureLogged = true;
            failed = true;
            LOGGER.warn(
                    "[Mod Compat] Could not inspect PlayerAnimator state; skipping Forcemaster arm-pivot cleanup to preserve active animations.",
                    exception
            );
        }
    }
}
