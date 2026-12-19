package ru.heeyyooy.modcompat.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Supplies BetterGrassify with the actual block context while Snappy Blocks
 * renders an animated block copy.
 *
 * The world can already contain air at the broken block's position, although
 * Snappy is still rendering the saved block state. BetterGrassify consults the
 * world at the block position and its neighbours to choose the side sprite.
 * Give that calculation the saved block state at the centre and real neighbour
 * states, without changing the world view used by Snappy's face culling,
 * lighting or animation.
 */
public final class BetterGrassifySnappyAccess {
    private static final String SNAPPY_RENDER_STATE =
            "io.github.profetgit.snappyblocks.pop.PopRenderState";

    private record RenderedBlock(BlockPos pos, BlockState state, BlockAndTintGetter level) {
    }

    private static final ThreadLocal<Deque<RenderedBlock>> RENDER_STACK =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static volatile Field posField;
    private static volatile Field stateField;
    private static volatile Field levelField;
    private static volatile boolean initialized;
    private static volatile boolean unavailable;

    private BetterGrassifySnappyAccess() {
    }

    /** Called at the start of Snappy's block-copy render method. */
    public static void beginSnappyRender(Object renderState) {
        if (renderState == null || !SNAPPY_RENDER_STATE.equals(renderState.getClass().getName()) || unavailable) {
            return;
        }

        try {
            initialize(renderState.getClass());

            BlockPos pos = (BlockPos) posField.get(renderState);
            BlockState state = (BlockState) stateField.get(renderState);
            Object rawLevel = levelField.get(renderState);

            if (pos == null || state == null || !(rawLevel instanceof BlockAndTintGetter level)) {
                return;
            }

            RENDER_STACK.get().push(new RenderedBlock(pos.immutable(), state, level));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            unavailable = true;
        }
    }

    /** Called when Snappy finishes drawing the block copy. */
    public static void endSnappyRender() {
        Deque<RenderedBlock> stack = RENDER_STACK.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            RENDER_STACK.remove();
        }
    }

    /**
     * During BetterGrassify's side-sprite calculation, read the saved copy
     * state at its centre and real neighbour states from the level. All other
     * BlockAndTintGetter operations still go to Snappy's original render view.
     */
    public static BlockAndTintGetter worldForGrassify(BlockAndTintGetter originalView) {
        Deque<RenderedBlock> stack = RENDER_STACK.get();
        if (stack.isEmpty() || originalView == null) {
            return originalView;
        }

        RenderedBlock rendered = stack.peek();
        if (!rendered.state().is(Blocks.GRASS_BLOCK)) {
            return originalView;
        }

        return (BlockAndTintGetter) Proxy.newProxyInstance(
                BlockAndTintGetter.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class},
                (proxy, method, args) -> {
                    if ("getBlockState".equals(method.getName())
                            && args != null
                            && args.length == 1
                            && args[0] instanceof BlockPos queriedPos) {
                        if (queriedPos.equals(rendered.pos())) {
                            return rendered.state();
                        }
                        return rendered.level().getBlockState(queriedPos);
                    }

                    try {
                        return method.invoke(originalView, args);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                }
        );
    }

    private static void initialize(Class<?> renderStateClass) throws ReflectiveOperationException {
        if (initialized) {
            return;
        }

        synchronized (BetterGrassifySnappyAccess.class) {
            if (initialized) {
                return;
            }

            posField = renderStateClass.getDeclaredField("pos");
            posField.setAccessible(true);

            stateField = renderStateClass.getDeclaredField("blockState");
            stateField.setAccessible(true);

            levelField = renderStateClass.getDeclaredField("level");
            levelField.setAccessible(true);

            initialized = true;
        }
    }
}
