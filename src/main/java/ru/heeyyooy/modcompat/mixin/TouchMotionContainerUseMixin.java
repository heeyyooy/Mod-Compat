package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.TouchMotionSpatialGuiCompat;

/**
 * Remembers the exact block clicked before the server opens its container screen.
 * This supplements Touch'n Motion's success-only tracking for interactions that return PASS.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class TouchMotionContainerUseMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void modcompat$rememberContainerOrigin(
            LocalPlayer player,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir) {
        TouchMotionSpatialGuiCompat.recordBlockUse(player, hit);
    }
}
