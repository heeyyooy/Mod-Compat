package ru.heeyyooy.modcompat.mixin;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Allows the client connection hook to preserve the Orbit Camera yaw in movement packets. */
@Mixin(ServerboundMovePlayerPacket.class)
public interface SwivelServerboundMovementPacketAccessor {
    @Accessor("yRot")
    float modcompat$getYRot();

    @Accessor("xRot")
    float modcompat$getXRot();

    @Mutable
    @Accessor("yRot")
    void modcompat$setYRot(float yaw);

    @Mutable
    @Accessor("xRot")
    void modcompat$setXRot(float pitch);
}
