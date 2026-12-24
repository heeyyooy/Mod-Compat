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
import ru.heeyyooy.modcompat.compat.SwivelFirstPersonHandPose;

/**
 * Corrects Punchy's complete first-person hand/held-item pose during Swivel Free Look.
 * The hook targets Punchy's public wrapper so it also covers its custom item rendering.
 */
@Pseudo
@Mixin(targets = "punchy.client.render.PunchyArmRenderer", remap = false)
public abstract class SwivelFirstPersonHandPoseMixin {
    @Unique
    private static final ThreadLocal<Boolean> modcompat$posePushed = new ThreadLocal<>();

    @Inject(
            method = "renderFirstPerson(Lnet/minecraft/client/renderer/ItemInHandRenderer;Lnet/minecraft/client/player/LocalPlayer;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            remap = false,
            require = 0
    )
    private static void modcompat$anchorPunchyHandsToPlayerBody(
            ItemInHandRenderer renderer,
            LocalPlayer player,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            CallbackInfo ci) {
        if (SwivelFirstPersonHandPose.push(player, partialTick, poseStack)) {
            modcompat$posePushed.set(Boolean.TRUE);
        }
    }

    @Inject(
            method = "renderFirstPerson(Lnet/minecraft/client/renderer/ItemInHandRenderer;Lnet/minecraft/client/player/LocalPlayer;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"),
            remap = false,
            require = 0
    )
    private static void modcompat$restorePunchyHandPose(
            ItemInHandRenderer renderer,
            LocalPlayer player,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            CallbackInfo ci) {
        if (Boolean.TRUE.equals(modcompat$posePushed.get())) {
            modcompat$posePushed.remove();
            poseStack.popPose();
        }
    }
}
