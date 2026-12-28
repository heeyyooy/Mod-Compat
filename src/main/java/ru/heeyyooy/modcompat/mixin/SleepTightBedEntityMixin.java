package ru.heeyyooy.modcompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.SleepTightBedEntityAccess;

import java.util.function.Supplier;

/**
 * Allows a side-face lay-down interaction to remain a lay-down even when
 * Sleep Tight's global sleep_immediately option is enabled.
 */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.sleep_tight.common.entities.BedEntity", remap = false)
public abstract class SleepTightBedEntityMixin implements SleepTightBedEntityAccess {
    @Unique
    private boolean modcompat$skipAutomaticSleep;

    @Override
    @Unique
    public void modcompat$skipAutomaticSleep() {
        this.modcompat$skipAutomaticSleep = true;
    }

    @Redirect(
            method = "tick()V",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;"
            ),
            remap = false
    )
    private Object modcompat$checkAutomaticSleep(Supplier<?> sleepImmediatelySetting) {
        if (this.modcompat$skipAutomaticSleep) {
            return Boolean.FALSE;
        }
        return sleepImmediatelySetting.get();
    }
}
