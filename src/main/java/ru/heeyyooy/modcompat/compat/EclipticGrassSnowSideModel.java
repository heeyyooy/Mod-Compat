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

/**
 * Adds BetterGrassify's own Better Snow texture to the horizontal faces of
 * Ecliptic's seasonal snowy-grass model. The original Ecliptic faces remain
 * underneath; only the added overlay quads are moved slightly outward to
 * avoid z-fighting. Top and bottom faces are never changed.
 */
public final class EclipticGrassSnowSideModel extends BakedModelWrapper<BakedModel> {
    private static final int VERTEX_STRIDE = 8;
    private static final int OFFSET_U = 4;
    private static final int OFFSET_V = 5;
    private static final float SIDE_OUTSET = 1.0F / 128.0F;

    private final TextureAtlasSprite snowSprite;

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

        List<BakedQuad> layered = new ArrayList<>(original.size() * 2);
        for (BakedQuad quad : original) {
            layered.add(quad);

            Direction face = quad.getDirection();
            if (face.getAxis() != Direction.Axis.Y) {
                layered.add(createSnowOverlay(quad, face));
            }
        }
        return layered;
    }

    /**
     * Mirrors BetterGrassify 1.8.8's UV remapping, then offsets the duplicate
     * quad along its outward face normal so the seasonal model remains visible
     * through any transparent pixels in the snow sprite.
     */
    private BakedQuad createSnowOverlay(BakedQuad original, Direction face) {
        int[] vertices = original.getVertices().clone();
        TextureAtlasSprite sourceSprite = original.getSprite();

        float sourceUSize = sourceSprite.getU1() - sourceSprite.getU0();
        float sourceVSize = sourceSprite.getV1() - sourceSprite.getV0();

        if (sourceUSize == 0.0F || sourceVSize == 0.0F) {
            return original;
        }

        for (int vertex = 0; vertex < 4; vertex++) {
            int base = vertex * VERTEX_STRIDE;

            float u = Float.intBitsToFloat(vertices[base + OFFSET_U]);
            float v = Float.intBitsToFloat(vertices[base + OFFSET_V]);

            float normalizedU = (u - sourceSprite.getU0()) / sourceUSize;
            float normalizedV = (v - sourceSprite.getV0()) / sourceVSize;

            float mappedU = snowSprite.getU0()
                    + normalizedU * (snowSprite.getU1() - snowSprite.getU0());
            float mappedV = snowSprite.getV0()
                    + normalizedV * (snowSprite.getV1() - snowSprite.getV0());

            vertices[base + OFFSET_U] = Float.floatToRawIntBits(mappedU);
            vertices[base + OFFSET_V] = Float.floatToRawIntBits(mappedV);

            float x = Float.intBitsToFloat(vertices[base]);
            float z = Float.intBitsToFloat(vertices[base + 2]);

            switch (face) {
                case NORTH -> z -= SIDE_OUTSET;
                case SOUTH -> z += SIDE_OUTSET;
                case WEST -> x -= SIDE_OUTSET;
                case EAST -> x += SIDE_OUTSET;
                default -> {
                    return original;
                }
            }

            vertices[base] = Float.floatToRawIntBits(x);
            vertices[base + 2] = Float.floatToRawIntBits(z);
        }

        return new BakedQuad(
                vertices,
                original.getTintIndex(),
                face,
                snowSprite,
                original.isShade(),
                original.hasAmbientOcclusion()
        );
    }
}
