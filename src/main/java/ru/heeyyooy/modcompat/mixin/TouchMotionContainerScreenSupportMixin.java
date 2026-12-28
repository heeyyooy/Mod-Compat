package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.TouchMotionSpatialGuiCompat;

/**
 * Lets Touch'n Motion recognize custom inventory block entities which implement Container
 * directly, without adding a compile-time dependency on Touch'n Motion itself.
 *
 * The exact clicked block and active menu are checked by Mod Compat's optional integration bridge.
 * Workstations such as crafting tables and brewing stands keep their specialized poses.
 */
@Pseudo
@Mixin(targets = "strm.touchnmotion.gesture.ContainerSearch", remap = false)
public abstract class TouchMotionContainerScreenSupportMixin {
    @Inject(method = "opened", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$recognizeContainerInterface(
            AbstractClientPlayer player,
            BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        if (!TouchMotionSpatialGuiCompat.isCurrentContainerAt(player, pos)) {
            return;
        }

        BlockEntity blockEntity = player.level().getBlockEntity(pos);
        if (blockEntity instanceof BrewingStandBlockEntity || !(blockEntity instanceof Container)) {
            return;
        }

        cir.setReturnValue(true);
    }
}
