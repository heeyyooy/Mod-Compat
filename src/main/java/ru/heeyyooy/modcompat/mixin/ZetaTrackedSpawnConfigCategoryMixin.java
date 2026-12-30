package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zeta stores the caller-supplied spawn category separately from the entity's
 * registered category. Correct the stored value before biome spawn lists read it.
 */
@Pseudo
@Mixin(targets = "org.violetmoon.zeta.world.EntitySpawnHandler$TrackedSpawnConfig", remap = false)
public abstract class ZetaTrackedSpawnConfigCategoryMixin {
    @Shadow @Final public EntityType<?> entityType;
    @Shadow @Final @Mutable public MobCategory classification;

    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void modcompat$matchRegisteredMobCategory(CallbackInfo ci) {
        MobCategory actualCategory = this.entityType.getCategory();
        if (this.classification != actualCategory) {
            this.classification = actualCategory;
        }
    }
}
