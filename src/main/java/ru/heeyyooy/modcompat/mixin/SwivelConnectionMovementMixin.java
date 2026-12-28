package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;
import ru.heeyyooy.modcompat.mixin.SwivelServerboundInteractPacketAccessor;

/**
 * Keeps mounted movement on the horse heading while briefly supplying Orbit aim to actions.
 * The rotation packet is queued immediately before the action and the saved horse rotation
 * immediately after it, so the server handles the action with aim but ticks the horse normally.
 */
@Mixin(Connection.class)
public abstract class SwivelConnectionMovementMixin {
    @Inject(
            method = "send(Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$alignPlayerBeforeAction(
            Packet<?> packet, CallbackInfo ci) {
        if (packet instanceof ServerboundPlayerActionPacket actionPacket) {
            ServerboundPlayerActionPacket.Action action = actionPacket.getAction();
            if (action == ServerboundPlayerActionPacket.Action.DROP_ITEM
                    || action == ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS
                    || action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
                    || action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK) {
                SwivelAimBridge.alignPlayerToOrbitAim(Minecraft.getInstance().player);
                SwivelAimBridge.beginMountedActionPacketRotation();
            } else if (action == ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM) {
                SwivelAimBridge.beginMountedActionPacketRotation();
            }
            return;
        }

        if (packet instanceof ServerboundInteractPacket interactPacket) {
            int targetId = ((SwivelServerboundInteractPacketAccessor) (Object) interactPacket)
                    .modcompat$getEntityId();
            SwivelAimBridge.logInteractPacket("BEFORE_ROTATION", targetId);
            SwivelAimBridge.beginMountedActionPacketRotation();
            SwivelAimBridge.logInteractPacket("READY_TO_SEND", targetId);
            return;
        }

        if (packet instanceof ServerboundUseItemPacket) {
            SwivelAimBridge.beginMountedActionPacketRotation();
            return;
        }

        if (packet instanceof ServerboundCustomPayloadPacket payloadPacket) {
            String payloadClass = payloadPacket.payload().getClass().getName();
            if ("net.bettercombat.network.Packets$C2S_AttackRequest".equals(payloadClass)) {
                // Better Combat sends its own attack request rather than ServerboundInteractPacket.
                // Send the camera rotation immediately before it so server-side hit effects and
                // knockback use the same direction as the client's target selection.
                SwivelAimBridge.beginMountedActionPacketRotation();
            } else if ("interactic.network.DropWithPowerPayload".equals(payloadClass)) {
                SwivelAimBridge.alignPlayerToOrbitAim(Minecraft.getInstance().player);
                SwivelAimBridge.beginMountedActionPacketRotation();
            }
            return;
        }

        if (packet instanceof ServerboundMovePlayerPacket movementPacket) {
            SwivelAimBridge.alignMovementPacket(movementPacket);
        }
    }

    @Inject(
            method = "send(Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("TAIL"),
            require = 0
    )
    private void modcompat$restoreHorseRotationAfterAction(
            Packet<?> packet, CallbackInfo ci) {
        if (packet instanceof ServerboundInteractPacket interactPacket) {
            int targetId = ((SwivelServerboundInteractPacketAccessor) (Object) interactPacket)
                    .modcompat$getEntityId();
            SwivelAimBridge.logInteractPacket("QUEUED", targetId);
            SwivelAimBridge.endMountedActionPacketRotation();
            return;
        }

        if (packet instanceof ServerboundUseItemPacket) {
            SwivelAimBridge.endMountedActionPacketRotation();
            return;
        }

        if (packet instanceof ServerboundPlayerActionPacket actionPacket) {
            ServerboundPlayerActionPacket.Action action = actionPacket.getAction();
            if (action == ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM
                    || action == ServerboundPlayerActionPacket.Action.DROP_ITEM
                    || action == ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS
                    || action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
                    || action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK) {
                SwivelAimBridge.endMountedActionPacketRotation();
            }
            return;
        }

        if (packet instanceof ServerboundCustomPayloadPacket payloadPacket) {
            String payloadClass = payloadPacket.payload().getClass().getName();
            if ("net.bettercombat.network.Packets$C2S_AttackRequest".equals(payloadClass)
                    || "interactic.network.DropWithPowerPayload".equals(payloadClass)) {
                SwivelAimBridge.endMountedActionPacketRotation();
            }
        }
    }
}
