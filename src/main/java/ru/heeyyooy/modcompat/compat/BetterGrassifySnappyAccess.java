package ru.heeyyooy.modcompat.compat;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Supplies BetterGrassify with the actual block context while Snappy Blocks
 * renders an animated block copy.
 *
 * Snappy's temporary View hides neighbouring blocks to expose the moving
 * block's faces. BetterGrassify needs the real neighbours to choose grass
 * side sprites. Some render paths call BetterGrassify's Fabric emitQuads
 * method, while others request vanilla BakedQuads directly. Both paths are
 * handled here.
 */
public final class BetterGrassifySnappyAccess {
    private static final String SNAPPY_RENDER_STATE =
            "io.github.profetgit.snappyblocks.pop.PopRenderState";
    private static final String BETTER_GRASSIFY_MODEL =
            "dev.ultimatchamp.bettergrass.model.BetterGrassifyBlockStateModel";

    private record RenderedBlock(BlockPos pos, BlockState state, BlockAndTintGetter level) {
    }

    private record RenderFrame(RenderedBlock block) {
    }

    private static final RenderFrame EMPTY_FRAME = new RenderFrame(null);
    private static final ThreadLocal<Deque<RenderFrame>> RENDER_STACK = new ThreadLocal<>();

    private static volatile Field posField;
    private static volatile Field stateField;
    private static volatile Field levelField;
    private static volatile boolean initialized;
    private static volatile boolean unavailable;

    private static volatile Class<?> cachedViewClass;
    private static volatile Field cachedViewOwnerField;

    private BetterGrassifySnappyAccess() {
    }

    /** Called at the start of Snappy's block-copy render method. */
    public static void beginSnappyRender(Object renderState) {
        if (renderState == null || !SNAPPY_RENDER_STATE.equals(renderState.getClass().getName())) {
            return;
        }

        try {
            RenderedBlock rendered = readRenderedBlock(renderState);
            push(rendered == null ? EMPTY_FRAME : new RenderFrame(rendered));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            push(EMPTY_FRAME);
        }
    }

    /** Called when Snappy finishes drawing the block copy. */
    public static void endSnappyRender() {
        Deque<RenderFrame> stack = RENDER_STACK.get();
        if (stack == null) {
            return;
        }

        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            RENDER_STACK.remove();
        }
    }

    /**
     * Keeps Snappy's temporary view for all rendering operations except
     * getBlockState calls made by BetterGrassify while choosing side sprites.
     *
     * The owner of Snappy's non-static inner View is also inspected as a
     * fallback, so this still works when a draw callback is not available.
     */
    public static BlockAndTintGetter worldForGrassify(BlockAndTintGetter originalView) {
        if (originalView == null) {
            return null;
        }

        RenderedBlock rendered = currentRenderedBlock();
        if (rendered == null) {
            rendered = renderedBlockFromSnappyView(originalView);
        }

        if (rendered == null || !rendered.state().is(Blocks.GRASS_BLOCK)) {
            return originalView;
        }

        RenderedBlock context = rendered;
        return (BlockAndTintGetter) Proxy.newProxyInstance(
                BlockAndTintGetter.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class},
                (proxy, method, args) -> {
                    if ("getBlockState".equals(method.getName())
                            && args != null
                            && args.length == 1
                            && args[0] instanceof BlockPos queriedPos) {
                        if (queriedPos.equals(context.pos())) {
                            return context.state();
                        }
                        return context.level().getBlockState(queriedPos);
                    }

                    try {
                        return method.invoke(originalView, args);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                }
        );
    }

    /**
     * Fallback for Snappy's vanilla BakedModel#getQuads render path. In that
     * path BetterGrassify's emitBlockQuads transform is not necessarily called,
     * so recreate its grass-side sprite selection on the moving model's quads.
     */
    public static List<BakedQuad> grassifySnappyQuads(
            Object model,
            BlockState modelState,
            List<BakedQuad> originalQuads
    ) {
        if (model == null
                || !BETTER_GRASSIFY_MODEL.equals(model.getClass().getName())
                || modelState == null
                || !modelState.is(Blocks.GRASS_BLOCK)
                || originalQuads == null
                || originalQuads.isEmpty()) {
            return originalQuads;
        }

        RenderedBlock rendered = currentRenderedBlock();
        if (rendered == null || !rendered.state().is(Blocks.GRASS_BLOCK)) {
            return originalQuads;
        }

        BlockState textureState = sideTextureState(rendered);
        if (textureState == null) {
            return originalQuads;
        }

        TextureAtlasSprite targetSprite = calculateTopSprite(textureState, rendered.pos(), model.getClass().getClassLoader());
        if (targetSprite == null) {
            return originalQuads;
        }

        List<BakedQuad> changedQuads = null;
        for (int i = 0; i < originalQuads.size(); i++) {
            BakedQuad quad = originalQuads.get(i);
            if (quad == null
                    || quad.getDirection() == null
                    || quad.getDirection().getAxis().isVertical()
                    || !isFullQuad(quad)) {
                continue;
            }

            TextureAtlasSprite sourceSprite = quad.getSprite();
            if (sourceSprite == null || sourceSprite == targetSprite) {
                continue;
            }

            BakedQuad replacement = remapSprite(quad, sourceSprite, targetSprite);
            if (replacement == null) {
                continue;
            }

            if (changedQuads == null) {
                changedQuads = new ArrayList<>(originalQuads);
            }
            changedQuads.set(i, replacement);
        }

        return changedQuads == null ? originalQuads : changedQuads;
    }

    private static BlockState sideTextureState(RenderedBlock rendered) {
        BlockPos pos = rendered.pos();
        BlockState state = rendered.state();
        BlockAndTintGetter level = rendered.level();

        boolean snowy = state.getOptionalValue(BlockStateProperties.SNOWY).orElse(false)
                && !level.getBlockState(pos.above()).isAir();

        String mode = betterGrassMode(BETTER_GRASSIFY_MODEL.getClass().getClassLoader());
        if ("OFF".equals(mode)) {
            return null;
        }
        if ("FAST".equals(mode)) {
            return snowy ? level.getBlockState(pos.above()) : state;
        }

        // Match BetterGrassify's FANCY canFullyConnect check.
        for (Direction face : Direction.Plane.HORIZONTAL) {
            BlockPos adjacentPos = pos.relative(face).below();
            BlockState adjacent = level.getBlockState(adjacentPos);
            BlockPos upPos = adjacentPos.above();
            BlockState up = level.getBlockState(upPos);

            if (state == adjacent
                    && (up.isAir()
                    || snowy
                    || !up.isFaceSturdy(level, upPos, Direction.DOWN))) {
                return snowy ? level.getBlockState(pos.above()) : state;
            }
        }

        // The caller handles one requested face at a time; the matching face
        // is selected by the more specific overload below.
        return null;
    }

    private static String betterGrassMode(ClassLoader loader) {
        try {
            Class<?> configClass = Class.forName(
                    "dev.ultimatchamp.bettergrass.config.BetterGrassifyConfig",
                    false,
                    loader
            );
            Object config = configClass.getMethod("load").invoke(null);
            Object general = configClass.getField("general").get(config);
            Object mode = general.getClass().getField("betterGrassMode").get(general);
            return String.valueOf(mode);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return "FANCY";
        }
    }

    private static TextureAtlasSprite calculateTopSprite(BlockState state, BlockPos pos, ClassLoader loader) {
        try {
            Class<?> calculator = Class.forName(
                    "dev.ultimatchamp.bettergrass.util.SpriteCalculator",
                    false,
                    loader
            );
            Method method = calculator.getMethod(
                    "calculateSprite",
                    BlockState.class,
                    Direction.class,
                    RandomSource.class
            );
            return (TextureAtlasSprite) method.invoke(
                    null,
                    state,
                    Direction.UP,
                    RandomSource.create(state.getSeed(pos))
            );
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            try {
                var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
                List<BakedQuad> topQuads = model.getQuads(
                        state,
                        Direction.UP,
                        RandomSource.create(state.getSeed(pos))
                );
                return topQuads.isEmpty() ? null : topQuads.getFirst().getSprite();
            } catch (LinkageError | RuntimeException ignoredAgain) {
                return null;
            }
        }
    }

    private static boolean isFullQuad(BakedQuad quad) {
        int[] vertices = quad.getVertices();
        int stride = DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;
        int positionOffset = DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.POSITION) / Integer.BYTES;
        if (stride <= 0 || vertices.length < stride * 4) {
            return false;
        }

        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int vertex = 0; vertex < 4; vertex++) {
            float y = Float.intBitsToFloat(vertices[vertex * stride + positionOffset + 1]);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }

        float tolerance = 1.0F / 16.0F;
        return minY <= tolerance && maxY >= 1.0F - tolerance;
    }

    private static BakedQuad remapSprite(
            BakedQuad quad,
            TextureAtlasSprite source,
            TextureAtlasSprite target
    ) {
        int[] sourceVertices = quad.getVertices();
        int stride = DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;
        int uvOffset = DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.UV0) / Integer.BYTES;
        if (stride <= 0 || sourceVertices.length < stride * 4 || uvOffset < 0 || uvOffset + 1 >= stride) {
            return null;
        }

        int[] vertices = sourceVertices.clone();
        float sourceWidth = source.getU1() - source.getU0();
        float sourceHeight = source.getV1() - source.getV0();
        if (sourceWidth == 0.0F || sourceHeight == 0.0F) {
            return null;
        }

        for (int vertex = 0; vertex < 4; vertex++) {
            int uvIndex = vertex * stride + uvOffset;
            float oldU = Float.intBitsToFloat(vertices[uvIndex]);
            float oldV = Float.intBitsToFloat(vertices[uvIndex + 1]);

            float relativeU = (oldU - source.getU0()) / sourceWidth;
            float relativeV = (oldV - source.getV0()) / sourceHeight;

            vertices[uvIndex] = Float.floatToRawIntBits(target.getU(relativeU * 16.0F));
            vertices[uvIndex + 1] = Float.floatToRawIntBits(target.getV(relativeV * 16.0F));
        }

        return new BakedQuad(
                vertices,
                quad.getTintIndex(),
                quad.getDirection(),
                target,
                quad.isShade(),
                quad.hasAmbientOcclusion()
        );
    }

    private static RenderedBlock currentRenderedBlock() {
        Deque<RenderFrame> stack = RENDER_STACK.get();
        return stack == null || stack.isEmpty() ? null : stack.peek().block();
    }

    private static RenderedBlock renderedBlockFromSnappyView(BlockAndTintGetter view) {
        Class<?> viewClass = view.getClass();
        if (!viewClass.getName().startsWith(SNAPPY_RENDER_STATE + "$")) {
            return null;
        }

        try {
            Field ownerField = findViewOwnerField(viewClass);
            if (ownerField == null) {
                return null;
            }

            Object owner = ownerField.get(view);
            if (owner == null || !SNAPPY_RENDER_STATE.equals(owner.getClass().getName())) {
                return null;
            }

            return readRenderedBlock(owner);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return null;
        }
    }

    private static Field findViewOwnerField(Class<?> viewClass) {
        if (cachedViewClass == viewClass) {
            return cachedViewOwnerField;
        }

        synchronized (BetterGrassifySnappyAccess.class) {
            if (cachedViewClass == viewClass) {
                return cachedViewOwnerField;
            }

            Field found = null;
            for (Class<?> type = viewClass; type != null && found == null; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (SNAPPY_RENDER_STATE.equals(field.getType().getName())) {
                        field.setAccessible(true);
                        found = field;
                        break;
                    }
                }
            }

            cachedViewClass = viewClass;
            cachedViewOwnerField = found;
            return found;
        }
    }

    private static RenderedBlock readRenderedBlock(Object renderState)
            throws ReflectiveOperationException {
        initialize(renderState.getClass());

        BlockPos pos = (BlockPos) posField.get(renderState);
        BlockState state = (BlockState) stateField.get(renderState);
        Object rawLevel = levelField.get(renderState);

        if (pos == null || state == null || !(rawLevel instanceof BlockAndTintGetter level)) {
            return null;
        }

        return new RenderedBlock(pos.immutable(), state, level);
    }

    private static void push(RenderFrame frame) {
        Deque<RenderFrame> stack = RENDER_STACK.get();
        if (stack == null) {
            stack = new ArrayDeque<>();
            RENDER_STACK.set(stack);
        }
        stack.push(frame);
    }

    private static void initialize(Class<?> renderStateClass) throws ReflectiveOperationException {
        if (unavailable) {
            throw new NoSuchFieldException("Snappy render-state fields are unavailable");
        }
        if (initialized) {
            return;
        }

        synchronized (BetterGrassifySnappyAccess.class) {
            if (initialized) {
                return;
            }

            try {
                posField = renderStateClass.getDeclaredField("pos");
                posField.setAccessible(true);

                stateField = renderStateClass.getDeclaredField("blockState");
                stateField.setAccessible(true);

                levelField = renderStateClass.getDeclaredField("level");
                levelField.setAccessible(true);

                initialized = true;
            } catch (ReflectiveOperationException | RuntimeException exception) {
                unavailable = true;
                throw exception;
            }
        }
    }
}
