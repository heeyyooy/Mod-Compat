package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.MountedHorseCombatState;

/**
 * Mirrors Shoulder Surfing's action-packet technique: send Orbit aim in the use-item packet
 * without changing the rider's persistent entity yaw and therefore without steering the horse.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class SwivelMountedUseItemPacketMixin {
    @Inject(
            method = {"lambda$useItem$5", "method_41929"},
            at = @At("TAIL"),
            cancellable = true,
            require = 0
    )
    private void modcompat$useOrbitAimForMountedItemUse(
            InteractionHand hand,
            Player player,
            MutableObject<InteractionResult> result,
            int sequence,
            CallbackInfoReturnable<Packet<?>> cir
    ) {
        if (!(player.getVehicle() instanceof AbstractHorse horse)) {
            return;
        }

        Vec2 aim = MountedHorseCombatState.aimRotation(horse, player);
        if (aim == null) {
            return;
        }

        cir.setReturnValue(new ServerboundUseItemPacket(
                hand,
                sequence,
                aim.y,
                aim.x
        ));
    }
}
