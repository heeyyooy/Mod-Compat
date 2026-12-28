package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SleepTightBedEntityAccess;

import java.lang.reflect.Field;
import java.util.function.Supplier;

/**
 * When Sleep Tight's sleep_immediately option is enabled, top-face RMB starts normal sleep,
 * while side-face RMB only lays the player down on a BedEntity.
 */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.sleep_tight.core.ModEvents", remap = false)
public abstract class SleepTightBedInteractionMixin {
    @Unique
    private static volatile Supplier<?> modcompat$sleepImmediatelySetting;

    @Unique
    private static volatile boolean modcompat$sleepImmediatelySettingResolved;

    @Redirect(
            method = "onRightClickBlock(Lnet/minecraft/world/entity/player/Player;"
                    + "Lnet/minecraft/world/level/Level;"
                    + "Lnet/minecraft/world/InteractionHand;"
                    + "Lnet/minecraft/world/phys/BlockHitResult;)"
                    + "Lnet/minecraft/world/InteractionResult;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;isSecondaryUseActive()Z"
            ),
            remap = false
    )
    private static boolean modcompat$chooseSleepOrLie(
            Player clickedPlayer,
            Player player,
            Level level,
            InteractionHand hand,
            BlockHitResult hitResult
    ) {
        // Leave Sleep Tight's original controls untouched unless its option is enabled.
        if (!modcompat$isSleepImmediatelyEnabled()) {
            return clickedPlayer.isSecondaryUseActive();
        }

        BlockState clickedState = level.getBlockState(hitResult.getBlockPos());
        if (clickedState.hasProperty(BedBlock.PART)
                && hitResult.getDirection() == Direction.UP) {
            // Let vanilla BedBlock interaction start ordinary sleep.
            return true;
        }

        // A side-face RMB keeps Sleep Tight's BedEntity lay-down action.
        return clickedPlayer.isSecondaryUseActive();
    }

    /**
     * With sleep_immediately enabled, Sleep Tight's BedEntity normally auto-starts sleep
     * after a few ticks. Mark only the BedEntity created by a side-face click so it remains
     * a lie-down interaction; Space can still start sleeping explicitly.
     */
    @Inject(
            method = "onRightClickBlock(Lnet/minecraft/world/entity/player/Player;"
                    + "Lnet/minecraft/world/level/Level;"
                    + "Lnet/minecraft/world/InteractionHand;"
                    + "Lnet/minecraft/world/phys/BlockHitResult;)"
                    + "Lnet/minecraft/world/InteractionResult;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/sleep_tight/common/entities/BedEntity;layDown("
                            + "Lnet/minecraft/world/level/block/state/BlockState;"
                            + "Lnet/minecraft/core/BlockPos;"
                            + "Lnet/minecraft/world/entity/player/Player;)V",
                    shift = At.Shift.AFTER
            ),
            remap = false
    )
    private static void modcompat$keepSideClickAsLying(
            Player player,
            Level level,
            InteractionHand hand,
            BlockHitResult hitResult,
            CallbackInfoReturnable<InteractionResult> cir
    ) {
        if (modcompat$isSleepImmediatelyEnabled()
                && player.getVehicle() instanceof SleepTightBedEntityAccess bedEntity) {
            bedEntity.modcompat$skipAutomaticSleep();
        }
    }

    @Unique
    private static boolean modcompat$isSleepImmediatelyEnabled() {
        Supplier<?> setting = modcompat$getSleepImmediatelySetting();
        if (setting == null) {
            return false;
        }

        try {
            return Boolean.TRUE.equals(setting.get());
        } catch (RuntimeException exception) {
            return false;
        }
    }

    @Unique
    private static Supplier<?> modcompat$getSleepImmediatelySetting() {
        if (modcompat$sleepImmediatelySettingResolved) {
            return modcompat$sleepImmediatelySetting;
        }

        synchronized (SleepTightBedInteractionMixin.class) {
            if (modcompat$sleepImmediatelySettingResolved) {
                return modcompat$sleepImmediatelySetting;
            }

            modcompat$sleepImmediatelySettingResolved = true;
            try {
                Class<?> configs = Class.forName(
                        "net.mehvahdjukaar.sleep_tight.configs.CommonConfigs",
                        true,
                        SleepTightBedInteractionMixin.class.getClassLoader()
                );
                Field field = configs.getField("SLEEP_IMMEDIATELY");
                Object value = field.get(null);
                if (value instanceof Supplier<?> supplier) {
                    modcompat$sleepImmediatelySetting = supplier;
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                modcompat$sleepImmediatelySetting = null;
            }
        }

        return modcompat$sleepImmediatelySetting;
    }
}
