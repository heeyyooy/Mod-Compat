package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.ColdSweatInhospitableAdvancementCompat;

/**
 * Suppresses the system-chat announcement for Cold Sweat's Inhospitable
 * advancement. Other advancement announcements and normal chat are untouched.
 */
@Mixin(ClientPacketListener.class)
public abstract class ColdSweatInhospitableChatMixin {
    @Inject(
            method = "handleSystemChat(Lnet/minecraft/network/protocol/game/ClientboundSystemChatPacket;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void modcompat$hideInhospitableChatAnnouncement(
            ClientboundSystemChatPacket packet,
            CallbackInfo ci
    ) {
        if (!packet.overlay()
                && ColdSweatInhospitableAdvancementCompat.containsInhospitableTitle(packet.content())) {
            ci.cancel();
        }
    }
}
