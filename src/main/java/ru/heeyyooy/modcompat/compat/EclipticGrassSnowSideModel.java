package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Uses BetterGrassify's own side-texture replacement on Ecliptic's seasonal
 * snowy-grass model. The existing Ecliptic quads are retextured in-place;
 * duplicate full-face quads are not emitted.
 */
public final class EclipticGrassSnowSideModel extends BakedModelWrapper<BakedModel> {
    private static final int VERTEX_STRIDE = 8;
    private static final int OFFSET_U = 4;
    private static final int OFFSET_V = 5;

    private final TextureAtlasSprite snowSprite;
    private final ConcurrentMap<BakedQuad, BakedQuad> retexturedQuads = new ConcurrentHashMap<>();

    public EclipticGrassSnowSideModel(BakedModel originalModel, TextureAtlasSprite snowSprite) {
        super(originalModel);
        this.snowSprite = snowSprite;
    }

    @Override
    public List<BakedQuad> getQuads(
            BlockState state,
            Direction side,
            RandomSource random,
            ModelData modelData,
            RenderType renderType
    ) {
        List<BakedQuad> original = super.getQuads(state, side, random, modelData, renderType);
        if (original.isEmpty() || snowSprite == null
                || (side != null && side.getAxis() == Direction.Axis.Y)) {
            return original;
        }

        List<BakedQuad> changed = null;
        for (int i = 0; i < original.size(); i++) {
            BakedQuad quad = original.get(i);
            Direction face = quad.getDirection();
            if (face == null || face.getAxis() == Direction.Axis.Y
                    || snowSprite == quad.getSprite()) {
                continue;
            }

            BakedQuad replacement = retexturedQuads.computeIfAbsent(quad, this::retextureSide);
            if (replacement == quad) {
                continue;
            }

            if (changed == null) {
                changed = new ArrayList<>(original);
            }
            changed.set(i, replacement);
        }

        return changed == null ? original : changed;
    }

    /**
     * Matches BetterGrassify 1.8.8's native UV remapping: preserve the quad's
     * geometry and map its normalized UV coordinates into the snow sprite.
     */
    private BakedQuad retextureSide(BakedQuad original) {
        TextureAtlasSprite sourceSprite = original.getSprite();
        if (sourceSprite == null) {
            return original;
        }

        float sourceUSize = sourceSprite.getU1() - sourceSprite.getU0();
        float sourceVSize = sourceSprite.getV1() - sourceSprite.getV0();
        if (sourceUSize == 0.0F || sourceVSize == 0.0F) {
            return original;
        }

        int[] vertices = original.getVertices().clone();
        for (int vertex = 0; vertex < 4; vertex++) {
            int base = vertex * VERTEX_STRIDE;

            float normalizedU = (Float.intBitsToFloat(vertices[base + OFFSET_U]) - sourceSprite.getU0())
                    / sourceUSize;
            float normalizedV = (Float.intBitsToFloat(vertices[base + OFFSET_V]) - sourceSprite.getV0())
                    / sourceVSize;

            float mappedU = snowSprite.getU0()
                    + normalizedU * (snowSprite.getU1() - snowSprite.getU0());
            float mappedV = snowSprite.getV0()
                    + normalizedV * (snowSprite.getV1() - snowSprite.getV0());

            vertices[base + OFFSET_U] = Float.floatToRawIntBits(mappedU);
            vertices[base + OFFSET_V] = Float.floatToRawIntBits(mappedV);
        }

        return new BakedQuad(
                vertices,
                original.getTintIndex(),
                original.getDirection(),
                snowSprite,
                original.isShade(),
                original.hasAmbientOcclusion()
        );
    }
}
