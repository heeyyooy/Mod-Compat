package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Swivel consumes mouse movement while Free Look is held, but returns false from turnCamera()
 * as soon as Alt is released. During the short smooth-return phase that lets vanilla rotate the
 * base player angle while FreeLook.advance() is interpolating toward it, moving the target every
 * frame and causing the view to shake.
 *
 * Return true without changing FreeLook's angles so Entity.turn() keeps consuming the mouse until
 * the return animation ends. Normal mouse input resumes immediately when Free Look becomes idle.
 */
@Pseudo
@Mixin(targets = "dev.swivel.client.SwivelRuntime", remap = false)
public abstract class SwivelFreeLookReturnMouseMixin {
    @Inject(
            method = "turnCamera(DD)Z",
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$consumeMouseDuringFreeLookReturn(
            double mouseX,
            double mouseY,
            CallbackInfoReturnable<Boolean> cir) {
        if (SwivelAimBridge.isFirstPersonFreeLookReturning(
                Minecraft.getInstance().player)) {
            cir.setReturnValue(true);
        }
    }
}
