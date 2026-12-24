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

        var look = camera.getLookVector();
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        float cameraPitch = (float) -Math.toDegrees(Math.atan2(look.y, horizontal));
        float cameraYaw = (float) (Math.toDegrees(Math.atan2(look.z, look.x)) - 90.0F);

        float bodyYaw = player.getViewYRot(partialTick);
        float bodyPitch = player.getViewXRot(partialTick);
        if (!Float.isFinite(cameraYaw) || !Float.isFinite(cameraPitch)
                || !Float.isFinite(bodyYaw) || !Float.isFinite(bodyPitch)) {
            return false;
        }

        Quaternionf cameraRotation = new Quaternionf().rotationYXZ(
                (float) Math.toRadians(-cameraYaw - 180.0F),
                (float) Math.toRadians(-cameraPitch),
                0.0F);
        Quaternionf bodyRotation = new Quaternionf().rotationYXZ(
                (float) Math.toRadians(-bodyYaw - 180.0F),
                (float) Math.toRadians(-bodyPitch),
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
