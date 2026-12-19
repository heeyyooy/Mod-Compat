package ru.heeyyooy.modcompat.compat.playeranimator;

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
    public static Object normalize(Object animation) {
        if (animation == null || failed) {
            return animation;
        }

        try {
            initialize();

            if (!beginTickField.getDeclaringClass().isInstance(animation)) {
                return animation;
            }

            if (beginTickField.getInt(animation) > 0) {
                return animation;
            }

            Object builder = mutableCopyMethod.invoke(animation);
            builderBeginTickField.setInt(builder, 1);
            return buildMethod.invoke(builder);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            failed = true;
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
}
