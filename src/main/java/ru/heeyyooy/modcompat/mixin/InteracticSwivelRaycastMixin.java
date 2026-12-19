package ru.heeyyooy.modcompat.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TallFlowerBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

/** Makes Interactic's custom dropped-item raycast use Swivel's orbit-camera direction. */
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
     * The integrated server can retain an interpolated view vector even after it has
     * accepted the rotation packet. Interactic uses getViewVector(1) for its server
     * raycast, so use the authoritative rotation fields directly on the logical server.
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

    /**
     * Interactic checks whether a block occludes the item after finding the item entity.
     * Some tall, non-solid plants still expose a block raycast shape in one or both halves.
     * Skip those plant shapes and continue the same ray so the dropped item behind them
     * remains targetable. All other collision blocks continue to occlude the pickup.
     */
    @Redirect(
            method = "raycastItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;",
                    remap = true),
            remap = false)
    private static HitResult modcompat$pickBlocksAlongServerRotation(
            Entity cameraEntity, double distance, float partialTicks, boolean includeFluids) {
        Vec3 start = cameraEntity.getEyePosition(partialTicks);
        Vec3 direction = cameraEntity.level().isClientSide
                ? cameraEntity.getViewVector(partialTicks)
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
                || state.getBlock() instanceof TallFlowerBlock
                || state.getBlock() instanceof TallSeagrassBlock
                || state.is(Blocks.LARGE_FERN);
    }
}
