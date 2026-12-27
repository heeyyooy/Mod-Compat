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
 * Animates the first-person hand/item pass backwards out of view during on-foot Swivel Free Look.
 * Punchy draws its custom arms in a RETURN injection, so this mixin has lower priority and
 * restores the PoseStack at TAIL, after Punchy's separate arm pass has rendered.
 */
@Mixin(value = ItemInHandRenderer.class, priority = 500)
public abstract class SwivelFirstPersonHandsHideMixin {
    @Unique
    private static final ThreadLocal<Boolean> modcompat$posePushed = new ThreadLocal<>();

    @Inject(
            method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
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
            at = @At("TAIL"),
            require = 1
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
