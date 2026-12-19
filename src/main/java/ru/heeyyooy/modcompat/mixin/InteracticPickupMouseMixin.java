package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.InteracticPickupInputBridge;

/**
 * Tracks the real RMB release edge so a quick second click is not mistaken
 * for the still-held pickup press.
 */
@Mixin(MouseHandler.class)
public abstract class InteracticPickupMouseMixin {
    @Inject(method = "onPress", at = @At("HEAD"))
    private void modcompat$trackPickupMouseButton(
            long window,
            int button,
            int action,
            int modifiers,
            CallbackInfo ci) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            return;
        }

        if (action == GLFW.GLFW_PRESS) {
            InteracticPickupInputBridge.onUseButtonPressed();
        } else if (action == GLFW.GLFW_RELEASE) {
            InteracticPickupInputBridge.onUseButtonReleased();
        }
    }
}
