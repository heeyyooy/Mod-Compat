package ru.heeyyooy.modcompat.mixin;

import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Integrated API already supports optional mob entries. Its IDAS spawner data
 * currently marks entries from optional mods as required, aborting the whole
 * spawner list when those mods are absent. Mark only those missing namespaces
 * optional before Integrated API resolves the entity type.
 */
@Pseudo
@Mixin(targets = "com.craisinlord.integrated_api.misc.mobspawners.MobSpawnerObj", remap = false)
public abstract class IntegratedApiOptionalSpawnerMobMixin {
    @Shadow
    public String name;

    @Shadow
    public boolean optional;

    @Inject(method = "setEntityType", at = @At("HEAD"), remap = false)
    private void modcompat$makeMissingOptionalEntityOptional(CallbackInfo ci) {
        if (this.name == null) {
            return;
        }

        int separator = this.name.indexOf(':');
        if (separator <= 0) {
            return;
        }

        String namespace = this.name.substring(0, separator);
        if (!ModList.get().isLoaded(namespace)) {
            this.optional = true;
        }
    }
}
