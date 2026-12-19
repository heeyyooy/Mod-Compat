package ru.heeyyooy.modcompat.compat.playeranimator;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Repairs the two More RPG Library Burstcrack animation definitions at the
 * PlayerAnimator registry boundary. Spell Engine uses KeyframeAnimation.beginTick
 * as the fade-in duration, and both upstream Burstcrack clips currently set it
 * to zero, which makes AbstractFadeModifier evaluate 0 / 0 on the first frame.
 *
 * Reflection keeps PlayerAnimator an optional dependency for Mod Compat.
 */
public final class BurstcrackAnimationAccess {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile boolean initialized;
    private static volatile boolean failed;
    private static Field beginTickField;
    private static Method mutableCopyMethod;
    private static Method buildMethod;
    private static Field builderBeginTickField;

    private BurstcrackAnimationAccess() {
    }

    /**
     * Returns the original animation if it is already safe. When it is a
     * zero-begin-tick KeyframeAnimation, returns a copy with beginTick = 1.
     */
    public static Object normalize(Object animation, String animationId) {
        if (animation == null || failed) {
            return animation;
        }

        try {
            initialize();

            if (!beginTickField.getDeclaringClass().isInstance(animation)) {
                return animation;
            }

            int beginTick = beginTickField.getInt(animation);
            if (beginTick > 0) {
                LOGGER.info("[Mod Compat] Loaded {} with safe beginTick={}.", animationId, beginTick);
                return animation;
            }

            Object builder = mutableCopyMethod.invoke(animation);
            builderBeginTickField.setInt(builder, 1);
            Object normalized = buildMethod.invoke(builder);

            LOGGER.warn(
                    "[Mod Compat] Corrected {} beginTick from {} to 1 before Spell Engine applies its fade-in.",
                    animationId,
                    beginTick
            );
            return normalized;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            logFailure(animationId, exception);
            return animation;
        }
    }

    private static void initialize() throws ReflectiveOperationException {
        if (initialized) {
            return;
        }

        synchronized (BurstcrackAnimationAccess.class) {
            if (initialized) {
                return;
            }

            Class<?> keyframeAnimationClass = Class.forName(
                    "dev.kosmx.playerAnim.core.data.KeyframeAnimation"
            );

            beginTickField = keyframeAnimationClass.getField("beginTick");
            mutableCopyMethod = keyframeAnimationClass.getMethod("mutableCopy");

            Class<?> builderClass = Class.forName(
                    "dev.kosmx.playerAnim.core.data.KeyframeAnimation$AnimationBuilder"
            );
            builderBeginTickField = builderClass.getField("beginTick");
            buildMethod = builderClass.getMethod("build");

            initialized = true;
        }
    }

    private static void logFailure(String animationId, Throwable exception) {
        if (failed) {
            return;
        }

        synchronized (BurstcrackAnimationAccess.class) {
            if (failed) {
                return;
            }

            failed = true;
            LOGGER.error(
                    "[Mod Compat] Could not inspect PlayerAnimator animation {}; its original data will be used.",
                    animationId,
                    exception
            );
        }
    }
}
