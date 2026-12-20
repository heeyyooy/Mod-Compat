package ru.heeyyooy.modcompat.mixin;

import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads the target entity ID from the outgoing entity-interaction packet for diagnostics. */
@Mixin(ServerboundInteractPacket.class)
public interface SwivelServerboundInteractPacketAccessor {
    @Accessor("entityId")
    int modcompat$getEntityId();
}
