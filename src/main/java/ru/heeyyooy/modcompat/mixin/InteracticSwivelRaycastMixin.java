package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

import java.util.function.Predicate;

/**
 * Makes Interactic's dropped-item raycast follow Swivel's Orbit Camera while preserving
 * the ordinary player interaction reach and server-side pickup validation.
 */
@Pseudo
@Mixin(targets = "interactic.util.Helpers", remap = false)
public abstract class InteracticSwivelRaycastMixin {
    @Inject(method = "raycastItem", at = @At("HEAD"), remap = false)
    private static void swivelInteracticCompat$beginOrbitAim(
            Entity cameraEntity,
            double reach,
            CallbackInfoReturnable<ItemEntity> cir) {
        SwivelAimBridge.begin(cameraEntity);
    }

    @Inject(method = "raycastItem", at = @At("RETURN"), remap = false)
    private static void swivelInteracticCompat$restorePlayerRotation(
            Entity cameraEntity,
            double reach,
            CallbackInfoReturnable<ItemEntity> cir) {
        SwivelAimBridge.end(cameraEntity, cir.getReturnValue());
    }

    /**
     * Interactic initially builds its item ray from Entity.getViewVector().
     * Swivel's beginAim temporarily synchronizes this vector to the Orbit Camera aim.
     */
    @Redirect(
            method = "raycastItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getViewVector(F)Lnet/minecraft/world/phys/Vec3;",
                    remap = true),
            remap = false)
    private static Vec3 modcompat$useSwivelAimDirection(Entity cameraEntity, float partialTicks) {
        if (cameraEntity.level().isClientSide) {
            return SwivelAimBridge.pickupRayDirection(cameraEntity, partialTicks);
        }

        return Vec3.directionFromRotation(cameraEntity.getXRot(), cameraEntity.getYRot());
    }

    /**
     * Interactic's broad-phase entity search normally begins at the player's eyes.
     * In Orbit Camera mode, move the ray origin to the rendered camera, but extend its
     * length by the camera/player offset so items within the original player reach remain
     * targetable even though the third-person camera sits several blocks behind the player.
     */
    @Redirect(
            method = "raycastItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
                    remap = true),
            remap = false)
    private static EntityHitResult modcompat$raycastFromRenderedCamera(
            Entity cameraEntity,
            Vec3 originalStart,
            Vec3 originalEnd,
            AABB originalBounds,
            Predicate<Entity> filter,
            double maxDistance) {
        if (!SwivelAimBridge.isPickupOrbitRayActive(cameraEntity)) {
            return ProjectileUtil.getEntityHitResult(
                    cameraEntity, originalStart, originalEnd, originalBounds, filter, maxDistance);
        }

        Vec3 start = SwivelAimBridge.pickupRayStart(cameraEntity, 0.0F);
        Vec3 direction = SwivelAimBridge.pickupRayDirection(cameraEntity, 1.0F);
        double playerReach = Math.sqrt(maxDistance);
        double cameraOffset = start.distanceTo(cameraEntity.getEyePosition(0.0F));
        double effectiveReach = playerReach + cameraOffset;

        Vec3 end = start.add(direction.scale(effectiveReach));
        AABB bounds = new AABB(start, end).inflate(1.0D);

        return ProjectileUtil.getEntityHitResult(
                cameraEntity, start, end, bounds, filter, effectiveReach * effectiveReach);
    }

    /**
     * Interactic measures the block-ray distance from Entity.position().
     * During an Orbit Camera raycast, that origin must be the same rendered camera position
     * used for item selection.
     */
    @Redirect(
            method = "raycastItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;position()Lnet/minecraft/world/phys/Vec3;",
                    remap = true),
            remap = false)
    private static Vec3 modcompat$useRenderedCameraPosition(Entity cameraEntity) {
        if (SwivelAimBridge.isPickupOrbitRayActive(cameraEntity)) {
            return SwivelAimBridge.pickupRayStart(cameraEntity, 0.0F);
        }

        return cameraEntity.position();
    }

    /**
     * Interactic checks whether a block occludes the item after finding the item entity.
     * Use the same rendered camera origin/direction as the item search and skip tall, transparent
     * plants (including both halves of peonies and rose bushes). Solid blocks remain occluders.
     */
    @Redirect(
            method = "raycastItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;",
                    remap = true),
            remap = false)
    private static HitResult modcompat$pickBlocksAlongRenderedCamera(
            Entity cameraEntity, double distance, float partialTicks, boolean includeFluids) {
        Vec3 start = SwivelAimBridge.pickupRayStart(cameraEntity, partialTicks);
        Vec3 direction = cameraEntity.level().isClientSide
                ? SwivelAimBridge.pickupRayDirection(cameraEntity, partialTicks)
                : Vec3.directionFromRotation(cameraEntity.getXRot(), cameraEntity.getYRot());
        Vec3 end = start.add(direction.scale(distance));

        Vec3 rayStart = start;
        for (int attempt = 0; attempt < 32; attempt++) {
            HitResult hit = cameraEntity.level().clip(new ClipContext(
                    rayStart,
                    end,
                    ClipContext.Block.COLLIDER,
                    includeFluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE,
                    cameraEntity));

            if (!(hit instanceof BlockHitResult blockHit)) {
                return hit;
            }

            BlockState state = cameraEntity.level().getBlockState(blockHit.getBlockPos());
            if (!modcompat$isTransparentTallPlant(state)) {
                return hit;
            }

            // Advance just past the plant surface and continue toward the same item.
            rayStart = blockHit.getLocation().add(direction.scale(1.0E-3));
        }

        // Reaching the safety limit must not make a normal solid block transparent.
        return cameraEntity.level().clip(new ClipContext(
                rayStart,
                end,
                ClipContext.Block.COLLIDER,
                includeFluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE,
                cameraEntity));
    }

    private static boolean modcompat$isTransparentTallPlant(BlockState state) {
        return state.getBlock() instanceof TallGrassBlock
                || state.getBlock() instanceof DoublePlantBlock
                || state.getBlock() instanceof TallSeagrassBlock;
    }
}
