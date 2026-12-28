package ru.heeyyooy.modcompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

import java.util.Optional;

/**
 * Interactic uses the player eye ray for both client targeting and server validation.
 * In Swivel Orbit Camera, the client must select items from the rendered camera ray,
 * then align the player's eye direction to that selected item before sending PickupPayload.
 * The server continues to validate from the player's eyes and normal interaction reach.
 */
@Pseudo
@Mixin(targets = "interactic.util.Helpers", remap = false)
public abstract class InteracticSwivelRaycastMixin {
    /**
     * Interactic's tooltip ray is fixed at 5 blocks, while its manual-pickup ray uses
     * ENTITY_INTERACTION_RANGE (normally 4.5 blocks in survival). Keep both client
     * checks aligned at the tooltip distance. The server independently validates up to 6 blocks.
     */
    @ModifyVariable(
            method = "raycastItem",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false)
    private static double modcompat$matchTooltipPickupReach(double reach) {
        return Math.max(reach, 5.0D);
    }

    /**
     * Replace only the local Orbit Camera targeting pass. The original method remains intact
     * for non-Orbit modes and on the server, where Interactic performs authoritative validation.
     */
    @Inject(method = "raycastItem", at = @At("HEAD"), cancellable = true, remap = false)
    private static void modcompat$raycastFromOrbitCamera(
            Entity cameraEntity,
            double reach,
            CallbackInfoReturnable<ItemEntity> cir) {
        if (!cameraEntity.level().isClientSide) {
            return;
        }

        SwivelAimBridge.begin(cameraEntity);
        if (!SwivelAimBridge.isPickupOrbitRayActive(cameraEntity)) {
            return;
        }

        ItemEntity targetedItem = modcompat$findItemOnCameraRay(
                cameraEntity, modcompat$matchTooltipPickupReach(reach));
        // End the temporary aim before returning. During an actual right-click pickup this
        // synchronizes the player's eye-to-item rotation before Interactic sends PickupPayload.
        SwivelAimBridge.end(cameraEntity, targetedItem);
        cir.setReturnValue(targetedItem);
    }

    /**
     * Interactic measures the block-ray length from Entity.position() (feet), but Entity.pick()
     * starts at getEyePosition(). Use the eye origin so the occlusion segment actually reaches
     * the targeted item instead of ending short by the player's eye height.
     */
    @Redirect(
            method = "raycastItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;position()Lnet/minecraft/world/phys/Vec3;",
                    remap = true),
            remap = false)
    private static Vec3 modcompat$measureOcclusionFromEyes(Entity cameraEntity) {
        return cameraEntity.getEyePosition(1.0F);
    }

    /**
     * The server calls the same Helpers.raycastItem method from PickupPayload.
     * Keep its original player-eye ray, but make the occlusion check ignore the upper/lower
     * shapes of tall plants and any other non-colliding foliage.
     */
    @Redirect(
            method = "raycastItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;",
                    remap = true),
            remap = false)
    private static HitResult modcompat$skipTallPlantsInServerOcclusion(
            Entity cameraEntity, double distance, float partialTicks, boolean includeFluids) {
        if (cameraEntity.level().isClientSide) {
            return cameraEntity.pick(distance, partialTicks, includeFluids);
        }

        Vec3 start = cameraEntity.getEyePosition(partialTicks);
        Vec3 direction = Vec3.directionFromRotation(cameraEntity.getXRot(), cameraEntity.getYRot());
        Vec3 end = start.add(direction.scale(distance));

        return modcompat$firstBlockingBlock(cameraEntity, start, end, direction, includeFluids);
    }

    /**
     * The server's getViewVector(1) may be interpolated. Use the rotation fields sent in the
     * movement packet immediately before PickupPayload, so the server ray matches the click.
     */
    @Redirect(
            method = "raycastItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getViewVector(F)Lnet/minecraft/world/phys/Vec3;",
                    remap = true),
            remap = false)
    private static Vec3 modcompat$useAuthoritativeServerRotation(Entity cameraEntity, float partialTicks) {
        if (cameraEntity.level().isClientSide) {
            return cameraEntity.getViewVector(partialTicks);
        }

        return Vec3.directionFromRotation(cameraEntity.getXRot(), cameraEntity.getYRot());
    }

    private static ItemEntity modcompat$findItemOnCameraRay(Entity cameraEntity, double playerReach) {
        Vec3 start = SwivelAimBridge.pickupRayStart(cameraEntity, 0.0F);
        Vec3 direction = SwivelAimBridge.pickupRayDirection(cameraEntity, 1.0F).normalize();
        Vec3 playerEye = cameraEntity.getEyePosition(1.0F);

        // Camera distance is in addition to the player's normal interaction reach.
        // Still reject items outside player reach, because the server validates from player eyes.
        double cameraReach = playerReach + start.distanceTo(playerEye);
        Vec3 end = start.add(direction.scale(cameraReach));
        AABB searchBounds = new AABB(start, end).inflate(1.0D);

        ItemEntity nearestItem = null;
        Vec3 nearestHitPosition = null;
        double nearestDistanceSqr = cameraReach * cameraReach;
        double playerReachSqr = playerReach * playerReach;

        for (Entity candidate : cameraEntity.level().getEntities(
                cameraEntity,
                searchBounds,
                entity -> entity instanceof ItemEntity)) {
            if (!(candidate instanceof ItemEntity item)) {
                continue;
            }

            AABB itemBounds = item.getBoundingBox().inflate(0.3D);
            Optional<Vec3> intersection = itemBounds.clip(start, end);
            if (intersection.isEmpty() && !itemBounds.contains(start)) {
                continue;
            }

            Vec3 hitPosition = intersection.orElse(start);
            double distanceSqr = start.distanceToSqr(hitPosition);
            if (distanceSqr >= nearestDistanceSqr) {
                continue;
            }

            // Interactic's server handler can only collect items within the player's reach.
            if (item.getBoundingBox().distanceToSqr(playerEye) > playerReachSqr) {
                continue;
            }

            nearestItem = item;
            nearestHitPosition = hitPosition;
            nearestDistanceSqr = distanceSqr;
        }

        if (nearestItem == null || nearestHitPosition == null) {
            return null;
        }

        // Test the same camera ray only up to the item. Tall plants and blocks with empty
        // collision shapes are passed through; ordinary solid blocks still stop pickup.
        if (modcompat$isOccludedBySolidBlock(
                cameraEntity, start, nearestHitPosition, direction)) {
            return null;
        }

        return nearestItem;
    }

    private static boolean modcompat$isOccludedBySolidBlock(
            Entity context, Vec3 start, Vec3 end, Vec3 direction) {
        Vec3 rayStart = start;

        for (int attempt = 0; attempt < 128; attempt++) {
            HitResult hit = context.level().clip(new ClipContext(
                    rayStart,
                    end,
                    ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE,
                    context));

            if (!(hit instanceof BlockHitResult blockHit)) {
                return false;
            }

            BlockPos pos = blockHit.getBlockPos();
            BlockState state = context.level().getBlockState(pos);
            if (!modcompat$isTransparentTallPlant(state)
                    && !state.getCollisionShape(context.level(), pos).isEmpty()) {
                return true;
            }

            Vec3 next = blockHit.getLocation().add(direction.scale(0.05D));
            if (next.distanceToSqr(end) <= 1.0E-6D) {
                return false;
            }
            rayStart = next;
        }

        return false;
    }

    /**
     * Interactic's normal server block pick uses outline shapes. Skip tall plants and
     * non-colliding foliage by advancing past their outline hit and continue the ray.
     */
    private static HitResult modcompat$firstBlockingBlock(
            Entity context, Vec3 start, Vec3 end, Vec3 direction, boolean includeFluids) {
        Vec3 rayStart = start;

        for (int attempt = 0; attempt < 128; attempt++) {
            HitResult hit = context.level().clip(new ClipContext(
                    rayStart,
                    end,
                    ClipContext.Block.OUTLINE,
                    includeFluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE,
                    context));

            if (!(hit instanceof BlockHitResult blockHit)) {
                return hit;
            }

            BlockPos pos = blockHit.getBlockPos();
            BlockState state = context.level().getBlockState(pos);
            if (!modcompat$isTransparentTallPlant(state)
                    && !state.getCollisionShape(context.level(), pos).isEmpty()) {
                return hit;
            }

            Vec3 next = blockHit.getLocation().add(direction.scale(0.05D));
            if (next.distanceToSqr(end) <= 1.0E-6D) {
                return BlockHitResult.miss(end, Direction.getNearest(direction.x, direction.y, direction.z),
                        BlockPos.containing(end));
            }
            rayStart = next;
        }

        return BlockHitResult.miss(end, Direction.getNearest(direction.x, direction.y, direction.z),
                BlockPos.containing(end));
    }

    private static boolean modcompat$isTransparentTallPlant(BlockState state) {
        return state.getBlock() instanceof TallGrassBlock
                || state.getBlock() instanceof DoublePlantBlock
                || state.getBlock() instanceof TallSeagrassBlock;
    }
}
