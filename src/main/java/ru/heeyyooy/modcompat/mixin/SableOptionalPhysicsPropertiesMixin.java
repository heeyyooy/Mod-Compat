package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sable's physics loader logs an error for every selector that refers to an
 * optional block or tag absent from the current mod set. Such definitions
 * cannot affect any block state, so skip only those unresolved entries.
 * When the optional mod/tag is present, Sable applies the definition normally.
 */
@Pseudo
@Mixin(
        targets = "dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertiesDefinitionLoader",
        remap = false
)
public abstract class SableOptionalPhysicsPropertiesMixin {
    @Inject(
            method = "applyToBlocks",
            at = @At("HEAD"),
            cancellable = true,
            require = 0,
            remap = false
    )
    private static void modcompat$skipUnresolvedSelector(
            @Coerce Object definition,
            CallbackInfo callbackInfo
    ) {
        try {
            Object selector = definition.getClass().getMethod("selector").invoke(definition);
            Object rawId = selector.getClass().getMethod("id").invoke(selector);
            Object rawTag = selector.getClass().getMethod("tag").invoke(selector);

            if (!(rawId instanceof ResourceLocation id) || !(rawTag instanceof Boolean isTag)) {
                return;
            }

            boolean registered = isTag
                    ? BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, id)).isPresent()
                    : BuiltInRegistries.BLOCK.containsKey(id);

            if (!registered) {
                callbackInfo.cancel();
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // If Sable changes its definition API, keep its original behavior as a fallback.
        }
    }
}
