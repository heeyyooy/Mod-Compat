package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

import java.lang.reflect.Method;

/**
 * Prevents Iron's Artifice's spyglass attachment from entering scope mode during on-foot
 * first-person Free Look. The regular weapon reticle remains untouched. Returning false from
 * isScoping also suppresses the scope overlay and FOV reduction for an already active scope.
 */
@Pseudo
@Mixin(targets = "io.redspace.irons_artifice.item.GunItem", remap = false)
public abstract class IronsArtificeFreeLookScopeMixin {
    @Unique
    private static volatile Method modcompat$hasGunSpyglassMethod;

    @Inject(
            method = "use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private void modcompat$cancelSpyglassUse(
            Level level,
            Player player,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!(player instanceof LocalPlayer)
                || !SwivelAimBridge.isOnFootFirstPersonFreeLookActive(player)) {
            return;
        }

        ItemStack stack = player.getItemInHand(hand);
        if (modcompat$hasGunSpyglass(stack)) {
            cir.setReturnValue(InteractionResultHolder.fail(stack));
        }
    }

    @Inject(
            method = "isScoping(Lnet/minecraft/world/entity/LivingEntity;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private static void modcompat$disableScopeStateDuringFreeLook(
            LivingEntity entity,
            CallbackInfoReturnable<Boolean> cir) {
        if (SwivelAimBridge.isOnFootFirstPersonFreeLookActive(entity)) {
            cir.setReturnValue(false);
        }
    }

    @Unique
    private static boolean modcompat$hasGunSpyglass(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        try {
            Method method = modcompat$hasGunSpyglassMethod;
            if (method == null) {
                Class<?> gunItem = Class.forName(
                        "io.redspace.irons_artifice.item.GunItem",
                        false,
                        IronsArtificeFreeLookScopeMixin.class.getClassLoader());
                method = gunItem.getMethod("hasGunSpyglass", ItemStack.class);
                modcompat$hasGunSpyglassMethod = method;
            }
            return Boolean.TRUE.equals(method.invoke(null, stack));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }
}
