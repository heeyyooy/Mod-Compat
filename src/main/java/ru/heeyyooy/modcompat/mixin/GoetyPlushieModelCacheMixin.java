package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.modcompat.compat.GoetyPlushieModelLayerCache;

/**
 * Goety calls EntityModelSet.bakeLayer(PLUSHIE) for every plushie render.
 * Cache only that layer while retaining a fresh cache after resource reload.
 */
@Pseudo
@Mixin(targets = "com.Polarice3.Goety.client.render.block.PlushieBlockEntityRenderer", remap = false)
public abstract class GoetyPlushieModelCacheMixin {
    @Redirect(
            method = "renderPlushie",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/geom/EntityModelSet;bakeLayer(Lnet/minecraft/client/model/geom/ModelLayerLocation;)Lnet/minecraft/client/model/geom/ModelPart;",
                    remap = true
            ),
            remap = false
    )
    private static ModelPart modcompat$cacheBlockPlushieLayer(EntityModelSet modelSet, ModelLayerLocation layer) {
        return GoetyPlushieModelLayerCache.getOrBake(modelSet, layer);
    }

    @Redirect(
            method = "renderItemPlushie",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/geom/EntityModelSet;bakeLayer(Lnet/minecraft/client/model/geom/ModelLayerLocation;)Lnet/minecraft/client/model/geom/ModelPart;",
                    remap = true
            ),
            remap = false
    )
    private static ModelPart modcompat$cacheItemPlushieLayer(EntityModelSet modelSet, ModelLayerLocation layer) {
        return GoetyPlushieModelLayerCache.getOrBake(modelSet, layer);
    }
}
