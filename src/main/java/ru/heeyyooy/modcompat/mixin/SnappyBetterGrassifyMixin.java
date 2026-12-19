package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * BetterGrassify replaces the side-face sprite of grass blocks with the top grass sprite.
 * Snappy Blocks draws an animated duplicate of a mined block for its mining pulse; with
 * BetterGrassify, that duplicate makes the grass-block side texture flicker against the
 * original chunk model.
 *
 * Keep the vanilla mining/crack rendering for grass blocks only when both mods are
 * installed. Snappy's hit particles and its other block animations remain untouched.
 */
@Pseudo
@Mixin(targets = "io.github.profetgit.snappyblocks.pulse.Pulses", remap = false)
public abstract class SnappyBetterGrassifyMixin {
    @Inject(
            method = "eligible(Lnet/minecraft/world/level/block/state/BlockState;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$skipGrassBlockMiningPulse(
            BlockState state,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (state != null
                && state.is(Blocks.GRASS_BLOCK)
                && ModList.get().isLoaded("bettergrass")) {
            cir.setReturnValue(false);
        }
    }
}
