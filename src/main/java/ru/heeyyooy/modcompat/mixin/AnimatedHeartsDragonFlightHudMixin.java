package ru.heeyyooy.modcompat.mixin;

import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

/** Hides Animated Hearts' custom player-health layer while mounted on a Book of Dragons dragon. */
@Pseudo
@Mixin(targets = "com.animatedhearts.client.hud.HeartHud", remap = false)
public abstract class AnimatedHeartsDragonFlightHudMixin {
    @Inject(
            method = "onRender(Lnet/neoforged/neoforge/client/event/RenderGuiLayerEvent$Pre;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void modcompat$hideAnimatedHeartsWhileMounted(
            RenderGuiLayerEvent.Pre event,
            CallbackInfo ci) {
        if (DragonFlightState.isRidingBookOfDragonsDragon()
                && VanillaGuiLayers.PLAYER_HEALTH.equals(event.getName())) {
            event.setCanceled(true);
            ci.cancel();
        }
    }
}
