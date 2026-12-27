package ru.heeyyooy.modcompat.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;

/**
 * Moves first-person items out of view during on-foot Swivel Free Look. Punchy's custom arm
 * renderer gets a slightly longer transition than the held item, so the weapon keeps its
 * established timing while the arm does not pop away too quickly.
 */
public final class SwivelFirstPersonHandsVisibility {
    private static final long ITEM_TRANSITION_NANOS = 100_000_000L;
    private static final long PUNCHY_HAND_TRANSITION_NANOS = 130_000_000L;
    private static final float BACKWARD_DISTANCE = 1.85F;

    private static LocalPlayer trackedPlayer;
    private static long lastUpdateNanos;
    private static float itemHiddenProgress;
    private static float punchyHiddenProgress;

    private SwivelFirstPersonHandsVisibility() {
    }

    /**
     * Updates both transitions and pushes the item-pass pose.
     *
     * @return true only after both the held item and Punchy arm have moved behind the camera
     */
    public static boolean pushHidePose(LocalPlayer player, PoseStack poseStack) {
        if (player == null || poseStack == null) {
            return true;
        }

        long now = System.nanoTime();
        if (trackedPlayer != player) {
            trackedPlayer = player;
            lastUpdateNanos = now;
            itemHiddenProgress = 0.0F;
            punchyHiddenProgress = 0.0F;
        }

        long elapsed = Math.max(0L, Math.min(PUNCHY_HAND_TRANSITION_NANOS,
                now - lastUpdateNanos));
        lastUpdateNanos = now;

        // A passenger must never inherit an in-progress Free Look hand offset.
        if (player.isPassenger()) {
            itemHiddenProgress = 0.0F;
            punchyHiddenProgress = 0.0F;
            lastUpdateNanos = now;
            poseStack.pushPose();
            return false;
        }

        boolean hiding = SwivelAimBridge.isOnFootFirstPersonFreeLookPresentationActive(player);
        float itemStep = (float) elapsed / ITEM_TRANSITION_NANOS;
        float punchyStep = (float) elapsed / PUNCHY_HAND_TRANSITION_NANOS;

        if (hiding) {
            itemHiddenProgress = Math.min(1.0F, itemHiddenProgress + itemStep);
            punchyHiddenProgress = Math.min(1.0F, punchyHiddenProgress + punchyStep);
        } else {
            itemHiddenProgress = Math.max(0.0F, itemHiddenProgress - itemStep);
            punchyHiddenProgress = Math.max(0.0F, punchyHiddenProgress - punchyStep);
        }

        if (itemHiddenProgress >= 1.0F && punchyHiddenProgress >= 1.0F) {
            return true;
        }

        poseStack.pushPose();
        // First-person items are rendered in camera space with forward along -Z.
        poseStack.translate(0.0D, 0.0D, BACKWARD_DISTANCE * itemHiddenProgress);
        return false;
    }

    /**
     * Extra camera-space offset applied only to Punchy's custom arm renderer. The main item
     * transform remains unchanged, so the held weapon keeps the original 100 ms hide/show.
     */
    public static float punchyAdditionalBackwardOffset() {
        return BACKWARD_DISTANCE * (punchyHiddenProgress - itemHiddenProgress);
    }

    /** Clears transient state after leaving the world or replacing the local player. */
    public static void reset() {
        trackedPlayer = null;
        lastUpdateNanos = 0L;
        itemHiddenProgress = 0.0F;
        punchyHiddenProgress = 0.0F;
    }
}
