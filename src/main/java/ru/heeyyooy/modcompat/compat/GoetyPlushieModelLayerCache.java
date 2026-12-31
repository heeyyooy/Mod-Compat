package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Goety re-bakes its plushie model layer for every block/item render.
 * Reuse the baked ModelPart tree for the lifetime of the active model set.
 * A weak key means a resource reload naturally switches to a fresh cache.
 */
public final class GoetyPlushieModelLayerCache {
    private static final Map<EntityModelSet, Map<ModelLayerLocation, ModelPart>> CACHE = new WeakHashMap<>();

    private GoetyPlushieModelLayerCache() {
    }

    public static ModelPart getOrBake(EntityModelSet modelSet, ModelLayerLocation layer) {
        synchronized (CACHE) {
            Map<ModelLayerLocation, ModelPart> layers =
                    CACHE.computeIfAbsent(modelSet, ignored -> new HashMap<>());
            return layers.computeIfAbsent(layer, modelSet::bakeLayer);
        }
    }
}
