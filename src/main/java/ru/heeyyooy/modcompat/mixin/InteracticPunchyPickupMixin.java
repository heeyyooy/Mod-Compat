package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.PunchyPickupBridge;

/**
 * Starts Punchy's first-person main-hand use/interaction animation when Interactic
 * has actually completed an item pickup for the local player.
 */
@Mixin(ClientPacketListener.class)
public abstract class InteracticPunchyPickupMixin {
    @Inject(method = "handleTakeItemEntity", at = @At("HEAD"))
    private void modcompat$playPunchyPickupAnimation(
            ClientboundTakeItemEntityPacket packet,
            CallbackInfo ci) {
        PunchyPickupBridge.onServerConfirmedPickup(packet.getPlayerId());
    }
}
