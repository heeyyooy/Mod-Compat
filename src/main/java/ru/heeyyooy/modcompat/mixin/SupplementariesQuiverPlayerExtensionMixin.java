package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.lang.reflect.Method;

/**
 * Supplementaries attaches its quiver directly to the player's body part. Player Extension X
 * animates the EMF model root as well, so apply that root transform before the body transform.
 * Only EMF model parts are changed; ordinary and non-EMF entity models keep vanilla rendering.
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
    private void modcompat$applyEmfRootBeforeQuiverBody(
            ModelPart body,
            PoseStack poseStack
    ) {
        ModelPart root = modcompat$getEmfRoot(body);
        if (root != null && root != body) {
            root.translateAndRotate(poseStack);
        }

        body.translateAndRotate(poseStack);
    }

    @Unique
    private static ModelPart modcompat$getEmfRoot(ModelPart part) {
        try {
            ClassLoader loader = part.getClass().getClassLoader();
            Class<?> emfPartClass = Class.forName(
                    "traben.entity_model_features.models.parts.EMFModelPart",
                    false,
                    loader
            );
            if (!emfPartClass.isInstance(part)) {
                return null;
            }

            Method getRoot = emfPartClass.getMethod("getRoot");
            Object root = getRoot.invoke(part);
            return root instanceof ModelPart modelPart ? modelPart : null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return null;
        }
    }
}
