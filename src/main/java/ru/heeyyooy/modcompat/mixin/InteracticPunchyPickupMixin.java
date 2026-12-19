package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.PunchyPickupBridge;

/**
 * Runs only after PacketUtils has moved the packet onto Minecraft's client thread.
 * This avoids scheduling Punchy animation requests from the Netty packet thread.
 */
@Mixin(ClientPacketListener.class)
public abstract class InteracticPunchyPickupMixin {
    @Inject(method = "handleTakeItemEntity", at = @At("TAIL"))
    private void modcompat$playPunchyPickupAnimation(
            ClientboundTakeItemEntityPacket packet,
            CallbackInfo ci) {
        PunchyPickupBridge.onServerConfirmedPickup(packet.getPlayerId());
    }
}
