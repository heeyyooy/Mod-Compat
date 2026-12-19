package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.InteracticPickupInputBridge;

/**
 * Uses the server's pickup packet only as an acknowledgement for a manually
 * targeted pickup. It never starts an animation for automatic item collection.
 */
@Mixin(ClientPacketListener.class)
public abstract class InteracticPickupConfirmMixin {
    @Inject(method = "handleTakeItemEntity", at = @At("TAIL"))
    private void modcompat$confirmManualPickup(
            ClientboundTakeItemEntityPacket packet,
            CallbackInfo ci) {
        InteracticPickupInputBridge.onServerConfirmedPickup(packet.getItemId(), packet.getPlayerId());
    }
}
