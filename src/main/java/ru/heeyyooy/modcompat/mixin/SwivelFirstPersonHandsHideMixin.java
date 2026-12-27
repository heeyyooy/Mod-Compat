package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Hide the complete first-person hand pass while Swivel Free Look is active.
 *
 * Punchy replaces vanilla arm rendering and Irons' Artifice renders its own Geo gun and arms
 * through the same ItemInHandRenderer pass. Cancelling here hides both mods' custom hands and
 * the held model together, so no arm or weapon appears to float while the camera looks backward.
 * Free Look remains active during its smooth return, keeping the hands hidden until the camera
 * has reached its normal view again.
 */
@Mixin(value = ItemInHandRenderer.class, priority = 3000)
public abstract class SwivelFirstPersonHandsHideMixin {
    @Inject(
            method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void modcompat$hideHandsAndHeldItemsDuringFreeLook(
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource.BufferSource bufferSource,
            LocalPlayer player,
            int packedLight,
            CallbackInfo ci) {
        if (SwivelAimBridge.isFirstPersonFreeLookActive(player)) {
            ci.cancel();
        }
    }
}
