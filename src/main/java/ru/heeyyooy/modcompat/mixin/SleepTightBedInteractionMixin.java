package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Gives Sleep Tight beds two distinct interactions without using Shift:
 * the top face starts normal vanilla sleep; clicking a side face uses Sleep Tight's
 * BedEntity so the player can simply lie on the bed. Shift remains available for getting up.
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
    private static boolean modcompat$chooseSleepOrLie(
            Player clickedPlayer,
            Player player,
            Level level,
            InteractionHand hand,
            BlockHitResult hitResult
    ) {
        BlockState clickedState = level.getBlockState(hitResult.getBlockPos());
        if (clickedState.hasProperty(BedBlock.PART)
                && hitResult.getDirection() == Direction.UP) {
            // Let the vanilla bed interaction start sleeping immediately.
            return true;
        }

        // A side-face click keeps Sleep Tight's normal lay-down action.
        return clickedPlayer.isSecondaryUseActive();
    }
}
