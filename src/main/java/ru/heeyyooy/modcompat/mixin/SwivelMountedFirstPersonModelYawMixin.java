package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Better Combat's first-person swing is rendered by Player Animator as a local player model.
 * While mounted Free Look is active, only that first-person render pass must use camera yaw;
 * modifying the render argument avoids rotating the real rider or the horse itself.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class SwivelMountedFirstPersonModelYawMixin {
    @ModifyArgs(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V"
            ),
            require = 1
    )
    private void modcompat$alignFirstPersonModelToMountedCamera(Args args) {
        Entity entity = (Entity) args.get(0);
        float originalYaw = args.get(3);
        args.set(3, SwivelAimBridge.mountedFreeLookRenderYaw(entity, originalYaw));
    }
}
