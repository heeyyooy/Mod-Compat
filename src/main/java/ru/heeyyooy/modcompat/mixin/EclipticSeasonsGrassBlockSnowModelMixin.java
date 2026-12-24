package ru.heeyyooy.modcompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Keeps Ecliptic's seasonal snow on top of grass blocks without letting its
 * replacement grass_block_snow side texture hide BetterGrassify's ghost snow.
 */
@Mixin(value = BakedModelWrapper.class, remap = false)
public abstract class EclipticSeasonsGrassBlockSnowModelMixin {
    private static final String ECLIPTIC_SNOWY_GRASS_MODEL =
            "com.teamtea.eclipticseasons.client.model.SnowyBakedModelWrapper";

    @Inject(
            method = "getQuads",
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 1
    )
    private void modcompat$keepBetterGrassifyGrassBlockSnowVisible(
            BlockState state,
            Direction side,
            RandomSource random,
            ModelData modelData,
            RenderType renderType,
            CallbackInfoReturnable<List<BakedQuad>> cir
    ) {
        if (state == null
                || !state.is(Blocks.GRASS_BLOCK)
                || side == Direction.UP
                || !this.getClass().getName().equals(ECLIPTIC_SNOWY_GRASS_MODEL)) {
            return;
        }

        // Ecliptic replaces the complete grass-block model with
        // minecraft:block/grass_block_snow. Keep that replacement's snowy top,
        // but restore vanilla grass-block quads on every other face so
        // BetterGrassify's independent side snow overlay remains visible.
        BlockState normalGrass = Blocks.GRASS_BLOCK.defaultBlockState();
        BakedModel normalGrassModel = Minecraft.getInstance()
                .getBlockRenderer()
                .getBlockModel(normalGrass);

        if (normalGrassModel != this) {
            cir.setReturnValue(normalGrassModel.getQuads(
                    normalGrass,
                    side,
                    random,
                    modelData,
                    renderType
            ));
        }
    }
}
