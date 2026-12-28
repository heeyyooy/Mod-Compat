package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Reverses Sleep Tight's vanilla bed-click modifier:
 * - ordinary RMB falls through to vanilla and starts sleeping immediately;
 * - Shift+RMB is treated as Sleep Tight's secondary-free interaction and lays the player down.
 *
 * Sleep Tight's sleep_immediately option should remain false so Shift+RMB stays in the resting pose.
 */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.sleep_tight.core.ModEvents", remap = false)
public abstract class SleepTightBedInteractionMixin {
    @Redirect(
            method = "onRightClickBlock(Lnet/minecraft/world/entity/player/Player;"
                    + "Lnet/minecraft/world/level/Level;"
                    + "Lnet/minecraft/world/InteractionHand;"
                    + "Lnet/minecraft/world/phys/BlockHitResult;)"
                    + "Lnet/minecraft/world/InteractionResult;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;isSecondaryUseActive()Z"
            ),
            remap = false
    )
    private static boolean modcompat$mapShiftRightClickToRest(Player player) {
        // The target call is made only after Sleep Tight has found a valid bed with BedData.
        // Return true for a normal click (let vanilla sleep), false for Shift (Sleep Tight laydown).
        return !player.isShiftKeyDown();
    }
}
