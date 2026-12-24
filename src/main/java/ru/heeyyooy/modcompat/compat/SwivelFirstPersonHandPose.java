package ru.heeyyooy.modcompat.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.joml.Quaternionf;

/**
 * Removes Swivel Free Look's camera-only rotation from Punchy's first-person hand/item pose.
 *
 * Punchy renders its first-person hand in the camera-oriented ItemInHandRenderer pose. During
 * Free Look this makes the arm and held item rotate with the camera even though the player's
 * body has not turned. Replace that camera orientation with the player's body orientation while
 * leaving the normal Punchy hand/weapon animation and local offsets intact.
 */
public final class SwivelFirstPersonHandPose {
    private SwivelFirstPersonHandPose() {
    }

    /**
     * Pushes a corrected pose when first-person Free Look is active.
     *
     * @return true when a matching push was performed and the caller must pop the pose
     */
    public static boolean push(LocalPlayer player, float partialTick, PoseStack poseStack) {
        if (player == null || poseStack == null
                || !SwivelAimBridge.isFirstPersonFreeLookActive(player)) {
            return false;
        }

        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.getEntity() != player) {
            return false;
        }

        // Do not use getViewYRot/getViewXRot here: Swivel redirects those accessors
        // to the Free Look camera angles. We need the actual entity/body rotation so the
        // hand remains anchored while the first-person camera turns independently.
        float bodyYaw = player.getYRot();
        float bodyPitch = player.getXRot();
        if (!Float.isFinite(bodyYaw) || !Float.isFinite(bodyPitch)) {
            return false;
        }

        // Camera.rotation() includes the exact orientation Swivel applied, including any roll.
        Quaternionf cameraRotation = new Quaternionf(camera.rotation());
        // Minecraft 1.21.1 Camera#setRotation convention: (PI - yaw, -pitch, 0).
        Quaternionf bodyRotation = new Quaternionf().rotationYXZ(
                (float) (Math.PI - Math.toRadians(bodyYaw)),
                (float) -Math.toRadians(bodyPitch),
                0.0F);

        // The incoming first-person pose is camera-oriented. Post-multiplying by
        // camera^-1 * body leaves Punchy's subsequent hand/item translations untouched,
        // but makes their world orientation follow the player rather than Free Look.
        Quaternionf correction = cameraRotation.invert().mul(bodyRotation);
        poseStack.pushPose();
        poseStack.mulPose(correction);
        return true;
    }
}
