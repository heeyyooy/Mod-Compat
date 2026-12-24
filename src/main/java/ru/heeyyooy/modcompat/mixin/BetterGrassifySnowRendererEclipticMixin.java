package ru.heeyyooy.modcompat.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.modcompat.compat.BetterGrassifyEclipticSnowCompat;

/**
 * Prevents Ecliptic's coplanar snow geometry from depth-occluding
 * BetterGrassify's ghost snow on seasonally snow-covered grass blocks.
 */
@Pseudo
@Mixin(targets = "dev.ultimatchamp.bettergrass.client.BetterSnowRenderer", remap = false)
public abstract class BetterGrassifySnowRendererEclipticMixin {
    @Unique
    private static final float modcompat$ECLIPTIC_SNOW_SIDE_SCALE = 1.003F;

    @Inject(
            method = "render(Lnet/neoforged/neoforge/client/event/AddSectionGeometryEvent$SectionRenderingContext;Lnet/minecraft/core/BlockPos;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V",
                    shift = At.Shift.AFTER,
                    remap = true
            ),
            remap = false,
            require = 1
    )
    private static void modcompat$liftTurfGhostSnowAboveEclipticOverlay(
            AddSectionGeometryEvent.SectionRenderingContext context,
            BlockPos origin,
            CallbackInfo ci,
            @Local BlockAndTintGetter region,
            @Local PoseStack poseStack,
            @Local BlockPos.MutableBlockPos pos
    ) {
        if (!region.getBlockState(pos).is(Blocks.GRASS_BLOCK)
                || !BetterGrassifyEclipticSnowCompat.isEclipticSeasonalSnow(region, pos)) {
            return;
        }

        // The current pose is already translated to this block. Expand only
        // X/Z by 0.3% around its center (about 0.024 px on a 16 px block).
        // This puts BetterGrassify's side quads just in front of Ecliptic's
        // coplanar grass_block_snow faces without removing Ecliptic's model.
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.scale(modcompat$ECLIPTIC_SNOW_SIDE_SCALE, 1.0F, modcompat$ECLIPTIC_SNOW_SIDE_SCALE);
        poseStack.translate(-0.5F, 0.0F, -0.5F);
    }
}
