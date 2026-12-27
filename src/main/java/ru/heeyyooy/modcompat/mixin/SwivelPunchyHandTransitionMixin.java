package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelFirstPersonHandsVisibility;

/**
 * Adds a separate, slightly slower camera-space transition to Punchy's custom first-person arm.
 * The held item keeps its existing hide timing.
 */
@Pseudo
@Mixin(targets = "punchy.client.render.PunchyArmRenderer", remap = false)
public abstract class SwivelPunchyHandTransitionMixin {
    @Unique
    private static final ThreadLocal<Boolean> modcompat$posePushed = new ThreadLocal<>();

    @Inject(
            method = "renderFirstPerson(Lnet/minecraft/client/renderer/ItemInHandRenderer;Lnet/minecraft/client/player/LocalPlayer;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            remap = false,
            require = 0
    )
    private static void modcompat$movePunchyArmSlightlySlower(
            ItemInHandRenderer itemRenderer,
            LocalPlayer player,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            CallbackInfo ci) {
        float additionalOffset = SwivelFirstPersonHandsVisibility.punchyAdditionalBackwardOffset();
        if (Math.abs(additionalOffset) < 1.0E-5F) {
            modcompat$posePushed.remove();
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.0D, 0.0D, additionalOffset);
        modcompat$posePushed.set(Boolean.TRUE);
    }

    @Inject(
            method = "renderFirstPerson(Lnet/minecraft/client/renderer/ItemInHandRenderer;Lnet/minecraft/client/player/LocalPlayer;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"),
            remap = false,
            require = 0
    )
    private static void modcompat$restorePunchyArmPose(
            ItemInHandRenderer itemRenderer,
            LocalPlayer player,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            CallbackInfo ci) {
        if (Boolean.TRUE.equals(modcompat$posePushed.get())) {
            modcompat$posePushed.remove();
            poseStack.popPose();
        }
    }
}
