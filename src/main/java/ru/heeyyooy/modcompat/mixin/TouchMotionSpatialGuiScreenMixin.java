package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.TouchMotionSpatialGuiCompat;

/** Resets stale Touch'n Motion container poses as soon as the active screen changes. */
@Mixin(Minecraft.class)
public abstract class TouchMotionSpatialGuiScreenMixin {
    @Inject(method = "setScreen", at = @At("TAIL"))
    private void modcompat$resetTouchMotionAfterScreenChange(Screen screen, CallbackInfo ci) {
        TouchMotionSpatialGuiCompat.onScreenChanged((Minecraft) (Object) this, screen);
    }
}
