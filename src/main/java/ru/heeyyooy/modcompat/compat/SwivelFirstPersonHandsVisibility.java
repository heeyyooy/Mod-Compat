package ru.heeyyooy.modcompat.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;

/**
 * Moves the complete first-person hand/item pass backwards behind the camera during Swivel
 * Free Look. A short eased transition avoids a hard pop; the renderer is skipped once the
 * models have fully passed behind the near plane. The reverse transition restores the hands
 * after Free Look has completely returned to its normal view.
 */
public final class SwivelFirstPersonHandsVisibility {
    private static final long TRANSITION_NANOS = 100_000_000L;
    private static final float BACKWARD_DISTANCE = 1.85F;

    private static LocalPlayer trackedPlayer;
    private static long lastUpdateNanos;
    private static float hiddenProgress;

    private SwivelFirstPersonHandsVisibility() {
    }

    /**
     * Updates the visibility transition and pushes a camera-space translation when visible.
     *
     * @return true when the hands have moved fully behind the camera and rendering should stop;
     *         false when a pose was pushed and must be popped by the caller
     */
    public static boolean pushHidePose(LocalPlayer player, PoseStack poseStack) {
        if (player == null || poseStack == null) {
            return true;
        }

        long now = System.nanoTime();
        if (trackedPlayer != player) {
            trackedPlayer = player;
            lastUpdateNanos = now;
            hiddenProgress = 0.0F;
        }

        long elapsed = Math.max(0L, Math.min(TRANSITION_NANOS, now - lastUpdateNanos));
        lastUpdateNanos = now;

        // Never move first-person arms while mounted. Reset immediately so mounting during
        // a transition cannot leave the hands hidden or offset on horseback.
        if (player.isPassenger()) {
            hiddenProgress = 0.0F;
            lastUpdateNanos = now;
            poseStack.pushPose();
            return false;
        }

        boolean hiding = SwivelAimBridge.isOnFootFirstPersonFreeLookActive(player);
        float step = Math.min(1.0F, (float) elapsed / TRANSITION_NANOS);
        hiddenProgress = hiding
                ? Math.min(1.0F, hiddenProgress + step)
                : Math.max(0.0F, hiddenProgress - step);

        if (hiddenProgress >= 1.0F) {
            return true;
        }

        poseStack.pushPose();
        // First-person items are rendered in camera space with forward along -Z.
        // Positive Z moves the arms and held model back behind the camera.
        poseStack.translate(0.0D, 0.0D, BACKWARD_DISTANCE * hiddenProgress);
        return false;
    }

    /** Clears transient state after leaving the world or replacing the local player. */
    public static void reset() {
        trackedPlayer = null;
        lastUpdateNanos = 0L;
        hiddenProgress = 0.0F;
    }
}
