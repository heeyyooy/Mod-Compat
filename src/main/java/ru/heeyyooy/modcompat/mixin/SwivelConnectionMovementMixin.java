package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/**
 * Keeps aimed actions and item drops aligned with Swivel Orbit Camera.
 *
 * Before a Q drop reaches the server, rotate the local player to the active Orbit Camera
 * direction and send the rotation packet first. This covers vanilla DROP_ITEM/DROP_ALL_ITEMS
 * as well as Interactic's custom DropWithPowerPayload used for charged throws.
 */
@Mixin(Connection.class)
public abstract class SwivelConnectionMovementMixin {
    @Inject(
            method = "send(Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$alignPlayerBeforeDrop(
            Packet<?> packet, CallbackInfo ci) {
        if (packet instanceof ServerboundPlayerActionPacket actionPacket) {
            ServerboundPlayerActionPacket.Action action = actionPacket.getAction();
            if (action == ServerboundPlayerActionPacket.Action.DROP_ITEM
                    || action == ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS) {
                SwivelAimBridge.alignPlayerToOrbitAim(Minecraft.getInstance().player);
            }
            return;
        }

        if (packet instanceof ServerboundCustomPayloadPacket payloadPacket
                && "interactic.network.DropWithPowerPayload"
                .equals(payloadPacket.payload().getClass().getName())) {
            SwivelAimBridge.alignPlayerToOrbitAim(Minecraft.getInstance().player);
            return;
        }

        if (packet instanceof ServerboundMovePlayerPacket movementPacket) {
            SwivelAimBridge.alignMovementPacket(movementPacket);
        }
    }
}
