package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Preserves Sleep Tight's native bed interaction:
 * right-click lays the player down, Space starts sleeping, and Shift gets up.
 *
 * A Shift-click-to-lay-down override is intentionally not used because Shift is also
 * Sleep Tight's dismount control while the player is mounted on its BedEntity.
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
    private static boolean modcompat$preserveNativeBedInteraction(Player player) {
        return player.isSecondaryUseActive();
    }
}
