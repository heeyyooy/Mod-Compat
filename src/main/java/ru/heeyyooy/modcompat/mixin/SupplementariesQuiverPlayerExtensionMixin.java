package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Supplementaries attaches its quiver to the player's body part but skips the model root.
 * Player Extension X animates/translates that root, so apply the root transform before the
 * body transform to keep the quiver attached to the animated player model.
 */
@Pseudo
@Mixin(
        targets = "net.mehvahdjukaar.supplementaries.client.renderers.entities.layers.QuiverLayer",
        remap = false
)
public abstract class SupplementariesQuiverPlayerExtensionMixin {
    @Redirect(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;"
                    + "ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/geom/ModelPart;"
                            + "translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
                    ordinal = 0,
                    remap = true
            ),
            remap = false
    )
    private void modcompat$applyRootBeforeQuiverBody(
            ModelPart body,
            PoseStack poseStack
    ) {
        EntityModel<?> parentModel =
                ((RenderLayerModelAccessor) (Object) this).modcompat$invokeGetParentModel();
        if (parentModel != null) {
            parentModel.root().translateAndRotate(poseStack);
        }

        body.translateAndRotate(poseStack);
    }
}
