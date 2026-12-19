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
 * Gives BetterGrassify the real block context while Snappy Blocks renders an
 * animated copy. Snappy's temporary View intentionally hides nearby blocks;
 * that is correct for face exposure, but it makes BetterGrassify choose the
 * wrong side sprite. Only BetterGrassify's block-state lookups are redirected.
 */
public final class BetterGrassifySnappyAccess {
    private static final String SNAPPY_RENDER_STATE =
            "io.github.profetgit.snappyblocks.pop.PopRenderState";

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
