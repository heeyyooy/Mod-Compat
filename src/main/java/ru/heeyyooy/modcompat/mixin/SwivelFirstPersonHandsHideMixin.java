package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelFirstPersonHandsVisibility;

/**
 * Animates the entire first-person hand pass backwards out of view during Swivel Free Look.
 * The pass includes Punchy's custom arm renderer and Irons' Artifice's Geo weapon/arms.
 */
@Mixin(value = ItemInHandRenderer.class, priority = 3000)
public abstract class SwivelFirstPersonHandsHideMixin {
    @Unique
    private static final ThreadLocal<Boolean> modcompat$posePushed = new ThreadLocal<>();

    @Inject(
            method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void modcompat$moveHandsBehindCamera(
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource.BufferSource bufferSource,
            LocalPlayer player,
            int packedLight,
            CallbackInfo ci) {
        if (SwivelFirstPersonHandsVisibility.pushHidePose(player, poseStack)) {
            modcompat$posePushed.remove();
            ci.cancel();
            return;
        }

        modcompat$posePushed.set(Boolean.TRUE);
    }

    @Inject(
            method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At("RETURN"),
            require = 0
    )
    private void modcompat$restoreHandPose(
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource.BufferSource bufferSource,
            LocalPlayer player,
            int packedLight,
            CallbackInfo ci) {
        if (Boolean.TRUE.equals(modcompat$posePushed.get())) {
            modcompat$posePushed.remove();
            poseStack.popPose();
        }
    }
}
