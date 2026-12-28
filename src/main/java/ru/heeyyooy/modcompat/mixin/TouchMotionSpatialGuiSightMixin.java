package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Touch'n Motion reads Minecraft.hitResult for its own player. That value is not a GUI target and
 * can remain pointed at the last chest after the player inventory or another non-world GUI opens.
 * Return a miss while such a screen is active, but retain the ray for actual block-container menus.
 */
@Pseudo
@Mixin(targets = "strm.touchnmotion.net.Inputs", remap = false)
public abstract class TouchMotionSpatialGuiSightMixin {
    @Inject(method = "sight", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$ignoreStaleWorldSight(
            AbstractClientPlayer player,
            double range,
            float partialTick,
            CallbackInfoReturnable<HitResult> cir) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player != minecraft.player || minecraft.screen == null) {
            return;
        }

        boolean activeWorldContainer = minecraft.screen instanceof AbstractContainerScreen<?> containerScreen
                && containerScreen.getMenu() == player.containerMenu
                && containerScreen.getMenu() != player.inventoryMenu;
        if (activeWorldContainer) {
            return;
        }

        Vec3 eye = player.getEyePosition(partialTick);
        cir.setReturnValue(BlockHitResult.miss(
                eye,
                Direction.UP,
                BlockPos.containing(eye)));
    }
}
