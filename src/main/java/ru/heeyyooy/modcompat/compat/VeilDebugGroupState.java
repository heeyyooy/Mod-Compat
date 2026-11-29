package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tracks Veil's OpenGL debug groups on the thread that owns the GL context.
 *
 * Veil 4.3.2 mirrors ActiveProfiler push/pop calls to glPushDebugGroup/glPopDebugGroup.
 * An unmatched pop on the render thread would underflow the OpenGL debug-group stack.
 */
public final class VeilDebugGroupState {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    private VeilDebugGroupState() {
    }

    public static void onPush() {
        DEPTH.set(DEPTH.get() + 1);
    }

    /**
     * @return true when a matching tracked push exists; false when the pop must be skipped
     */
    public static boolean onPop() {
        int depth = DEPTH.get();
        if (depth <= 0) {
            if (WARNED.compareAndSet(false, true)) {
                LOGGER.warn("[Mod Compat] Suppressed an unmatched Veil GL debug-group pop to prevent GL_STACK_UNDERFLOW.");
            }
            return false;
        }

        if (depth == 1) {
            DEPTH.remove();
        } else {
            DEPTH.set(depth - 1);
        }
        return true;
    }
}
