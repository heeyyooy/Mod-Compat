package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.MountedHorseCombatState;
import ru.heeyyooy.modcompat.compat.MountedCombatStatePayload;

/** Starts the shared horse-heading state as soon as an aimed weapon begins use. */
@Mixin(LivingEntity.class)
public abstract class SwivelMountedWeaponUseMixin {
    @Inject(
            method = "startUsingItem(Lnet/minecraft/world/InteractionHand;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void modcompat$beginMountedWeaponUse(InteractionHand hand, CallbackInfo ci) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!(entity instanceof Player player)) {
            return;
        }

        UseAnim animation = player.getItemInHand(hand).getUseAnimation();
        if (animation == UseAnim.BOW
                || animation == UseAnim.CROSSBOW
                || animation == UseAnim.SPEAR) {
            MountedHorseCombatState.begin(player, 8);
            if (player.level().isClientSide) {
                MountedCombatStatePayload.sendIfSupported();
            }
        }
    }
}
