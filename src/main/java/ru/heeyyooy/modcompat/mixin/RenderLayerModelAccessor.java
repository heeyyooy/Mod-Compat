package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Invokes the parent model getter declared by RenderLayer for optional feature-layer mixins. */
@Mixin(RenderLayer.class)
public interface RenderLayerModelAccessor {
    @Invoker("getParentModel")
    EntityModel<?> modcompat$invokeGetParentModel();
}
