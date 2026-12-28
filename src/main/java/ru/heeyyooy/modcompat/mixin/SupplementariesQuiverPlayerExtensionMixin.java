package ru.heeyyooy.modcompat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

import java.lang.reflect.Method;
import java.util.function.Supplier;

/**
 * Gives a Supplementaries quiver stored in Curios a proper waist attachment.
 *
 * Supplementaries defaults to THIGH placement. For a Curios quiver we use its native HIP
 * placement, then add a small gait-driven sway. The EMF model root is applied for normal
 * movement so Player Extension X body/root animation is inherited. When the local player
 * rides a Book of Dragons dragon, FAUNA's rider pose already repositions the humanoid parts;
 * applying the separate EMF root transform on top would make the quiver drift away.
 */
@Pseudo
@Mixin(
        targets = "net.mehvahdjukaar.supplementaries.client.renderers.entities.layers.QuiverLayer",
        remap = false
)
public abstract class SupplementariesQuiverPlayerExtensionMixin {
    @Unique
    private boolean modcompat$curiosQuiver;

    @Unique
    private boolean modcompat$dragonRider;

    @Unique
    private float modcompat$limbSwing;

    @Unique
    private float modcompat$limbSwingAmount;

    @Unique
    private float modcompat$ageInTicks;

    private static final String RENDER_METHOD =
            "render(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;"
                    + "ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V";

    /** Capture this render call's player and movement values for the transforms below. */
    @Inject(method = RENDER_METHOD, at = @At("HEAD"), remap = false, require = 1)
    private void modcompat$captureQuiverMotion(
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight,
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float partialTick,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        this.modcompat$curiosQuiver = modcompat$isCuriosQuiver(entity);
        this.modcompat$limbSwing = limbSwing;
        this.modcompat$limbSwingAmount = limbSwingAmount;
        this.modcompat$ageInTicks = ageInTicks;

        Minecraft minecraft = Minecraft.getInstance();
        this.modcompat$dragonRider = entity == minecraft.player
                && DragonFlightState.isRidingBookOfDragonsDragon();
    }

    /**
     * Supplementaries' default mode is THIGH. A quiver actually stored in Curios belongs
     * on the belt, so select Supplementaries' own HIP transform without changing its config.
     */
    @Redirect(
            method = RENDER_METHOD,
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;",
                    ordinal = 0
            ),
            remap = false,
            require = 1
    )
    private Object modcompat$useHipPlacementForCurios(Supplier<?> configuredMode) {
        Object mode = configuredMode.get();
        if (!this.modcompat$curiosQuiver || mode == null || !mode.getClass().isEnum()) {
            return mode;
        }

        Object[] values = mode.getClass().getEnumConstants();
        if (values != null) {
            for (Object value : values) {
                if (value instanceof Enum<?> enumValue && "HIP".equals(enumValue.name())) {
                    return value;
                }
            }
        }
        return mode;
    }

    /**
     * Recreates the parent-root transform omitted by Supplementaries' extra render layer,
     * then attaches the item to the animated body. RiderAnimator owns the mounted body pose,
     * so its result is used directly without layering EMF's independent root offset over it.
     */
    @Redirect(
            method = RENDER_METHOD,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/geom/ModelPart;"
                            + "translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
                    ordinal = 0,
                    remap = true
            ),
            remap = false,
            require = 1
    )
    private void modcompat$attachQuiverToAnimatedWaist(
            ModelPart body,
            PoseStack poseStack
    ) {
        if (!this.modcompat$dragonRider) {
            ModelPart root = modcompat$getEmfRoot(body);
            if (root != null && root != body) {
                root.translateAndRotate(poseStack);
            }
        }

        body.translateAndRotate(poseStack);

        if (this.modcompat$curiosQuiver) {
            modcompat$applyQuiverSway(poseStack);
        }
    }

    /** Apply a restrained strap-like swing, strongest while running and barely visible at rest. */
    @Unique
    private void modcompat$applyQuiverSway(PoseStack poseStack) {
        float movement = Math.min(1.0F, Math.abs(this.modcompat$limbSwingAmount));
        float phase = this.modcompat$limbSwing * 0.6662F;

        float pitch = (float) Math.cos(phase * 2.0F) * 0.018F * movement;
        float roll = (float) Math.sin(phase) * 0.035F * movement;
        float idle = (float) Math.sin(this.modcompat$ageInTicks * 0.08F) * 0.004F;

        if (this.modcompat$dragonRider) {
            Entity vehicle = Minecraft.getInstance().player == null
                    ? null
                    : Minecraft.getInstance().player.getVehicle();
            Vec3 velocity = vehicle == null ? Vec3.ZERO : vehicle.getDeltaMovement();
            float mountMotion = Math.min(1.0F, (float) velocity.horizontalDistance() * 0.3F);
            pitch += (float) Math.sin(this.modcompat$ageInTicks * 0.13F) * 0.012F * mountMotion;
            roll += (float) Math.cos(this.modcompat$ageInTicks * 0.11F) * 0.016F * mountMotion;
        }

        poseStack.mulPose(Axis.XP.rotation(pitch));
        poseStack.mulPose(Axis.ZP.rotation(roll + idle));
    }

    @Unique
    private static boolean modcompat$isCuriosQuiver(LivingEntity entity) {
        try {
            Method getQuiverSlot = entity.getClass().getMethod("supplementaries$getQuiverSlot");
            Object slotReference = getQuiverSlot.invoke(entity);
            return slotReference != null
                    && "net.mehvahdjukaar.supplementaries.integration.CuriosCompat$Curio"
                    .equals(slotReference.getClass().getName());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return false;
        }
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

    /** Avoid retaining a player's render state between layer invocations. */
    @Inject(method = RENDER_METHOD, at = @At("RETURN"), remap = false, require = 1)
    private void modcompat$clearQuiverRenderState(
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight,
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float partialTick,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        this.modcompat$curiosQuiver = false;
        this.modcompat$dragonRider = false;
        this.modcompat$limbSwing = 0.0F;
        this.modcompat$limbSwingAmount = 0.0F;
        this.modcompat$ageInTicks = 0.0F;
    }
}
