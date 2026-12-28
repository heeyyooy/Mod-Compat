package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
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
 * Lets Touch'n Motion's container-search gesture recognize inventory block entities which
 * implement Container directly instead of extending BaseContainerBlockEntity.
 *
 * The exact clicked block is supplied by TouchMotionSpatialGuiCompat when its world menu opens.
 * Workstations such as crafting tables and brewing stands keep their existing specialized poses.
 */
@Pseudo
@Mixin(targets = "strm.touchnmotion.gesture.ContainerSearch", remap = false)
public abstract class TouchMotionContainerScreenSupportMixin {
    @Inject(method = "opened", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$recognizeContainerInterface(
            AbstractClientPlayer player,
            BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player != minecraft.player
                || !Boolean.TRUE.equals(strm.touchnmotion.net.Inputs.menu(player))) {
            return;
        }

        BlockPos menuPos = strm.touchnmotion.net.Inputs.menuPos(player);
        if (!pos.equals(menuPos)) {
            return;
        }

        BlockEntity blockEntity = player.level().getBlockEntity(pos);
        if (blockEntity instanceof BrewingStandBlockEntity || !(blockEntity instanceof Container)) {
            return;
        }

        cir.setReturnValue(true);
    }
}
