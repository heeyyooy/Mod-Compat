package ru.heeyyooy.modcompat.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Keeps later vanilla position/rotation packets from replacing the Orbit Camera facing with
 * Swivel's movement-facing yaw while a spell or melee attack is active.
 */
@Mixin(Connection.class)
public abstract class SwivelConnectionMovementMixin {
    @Inject(
            method = "send(Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$preserveOrbitAimInMovementPacket(
            Packet<?> packet, CallbackInfo ci) {
        if (packet instanceof ServerboundMovePlayerPacket movementPacket) {
            SwivelAimBridge.alignMovementPacket(movementPacket);
        }
    }
}
