package ru.heeyyooy.modcompat.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * Snappy Blocks renders moving copies with a temporary BlockAndTintGetter view.
 * That view deliberately reports air around a loose copy so its newly exposed
 * faces can be drawn. BetterGrassify also uses getBlockState() to decide which
 * sprite belongs on a grass block's side; seeing the temporary air changes that
 * decision and makes its grass overlay flicker while the copy moves.
 *
 * Give BetterGrassify a read-only view of the real neighbour block states for
 * sprite selection, while delegating every other query to Snappy's original
 * view. The renderer's original culling predicate is not replaced, so Snappy
 * still draws the exposed faces and retains the complete animation.
 */
public final class BetterGrassifySnappyAccess {
    private static final String SNAPPY_VIEW =
            "io.github.profetgit.snappyblocks.pop.PopRenderState$View";

    private static volatile Field outerField;
    private static volatile Field stateField;
    private static volatile Field levelField;
    private static volatile boolean initialized;
    private static volatile boolean unavailable;

    private BetterGrassifySnappyAccess() {
    }

    public static BlockAndTintGetter preserveRealNeighborStates(BlockAndTintGetter view) {
        if (view == null || !SNAPPY_VIEW.equals(view.getClass().getName()) || unavailable) {
            return view;
        }

        try {
            initialize(view.getClass());

            Object renderState = outerField.get(view);
            BlockState animatedState = (BlockState) stateField.get(renderState);
            if (animatedState == null || !animatedState.is(Blocks.GRASS_BLOCK)) {
                return view;
            }

            Object rawLevel = levelField.get(renderState);
            if (!(rawLevel instanceof BlockAndTintGetter realLevel)) {
                return view;
            }

            return (BlockAndTintGetter) Proxy.newProxyInstance(
                    BlockAndTintGetter.class.getClassLoader(),
                    new Class<?>[]{BlockAndTintGetter.class},
                    (proxy, method, args) -> {
                        if ("getBlockState".equals(method.getName())
                                && args != null
                                && args.length == 1
                                && args[0] instanceof BlockPos pos) {
                            return realLevel.getBlockState(pos);
                        }

                        try {
                            return method.invoke(view, args);
                        } catch (InvocationTargetException exception) {
                            throw exception.getCause();
                        }
                    }
            );
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            unavailable = true;
            return view;
        }
    }

    private static void initialize(Class<?> viewClass) throws ReflectiveOperationException {
        if (initialized) {
            return;
        }

        synchronized (BetterGrassifySnappyAccess.class) {
            if (initialized) {
                return;
            }

            outerField = viewClass.getDeclaredField("this$0");
            outerField.setAccessible(true);

            Class<?> renderStateClass = outerField.getType();
            stateField = renderStateClass.getDeclaredField("blockState");
            stateField.setAccessible(true);

            levelField = renderStateClass.getDeclaredField("level");
            levelField.setAccessible(true);

            initialized = true;
        }
    }
}
