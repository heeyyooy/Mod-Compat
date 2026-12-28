package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Clears Touch'n Motion's cached container gesture when a world-container screen is left.
 *
 * Touch'n Motion deliberately does not collect poses for the local player in first person.
 * Consequently, a container gesture can otherwise remain in its last rendered state until the
 * player model is rendered again (for example after switching to third person).
 *
 * The bridge uses reflection so Mod Compat remains optional with respect to Touch'n Motion.
 */
public final class TouchMotionSpatialGuiCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static boolean lookupComplete;
    private static boolean lookupFailed;
    private static Method interactionSuspend;
    private static Method containerStatesForget;
    private static Object containerSearchStates;
    private static Method clientHandsMenuChanged;
    private static Method clientHandsUsed;

    private static BlockPos pendingBlockUse;
    private static Object pendingBlockUseLevel;
    private static long pendingBlockUseTick = Long.MIN_VALUE;
    private static BlockPos activeContainerPos;
    private static Object activeContainerLevel;

    private TouchMotionSpatialGuiCompat() {
    }

    /**
     * Called after Minecraft has installed a new screen. A real block-container screen is kept
     * active; closing it or opening any other GUI immediately clears the local container pose.
     */
    public static void onScreenChanged(Minecraft minecraft, Screen screen) {
        if (minecraft == null || minecraft.player == null || !ModList.get().isLoaded("touch_n_motion")) {
            return;
        }

        if (isActiveWorldContainer(minecraft.player, screen)) {
            bindPendingBlockUse(minecraft.player);
            return;
        }

        pendingBlockUse = null;
        pendingBlockUseLevel = null;
        pendingBlockUseTick = Long.MIN_VALUE;
        activeContainerPos = null;
        activeContainerLevel = null;
        clearContainerPose(minecraft.player);
    }

    /** Captures the block click that may open a container, even when the interaction result is PASS. */
    public static void recordBlockUse(LocalPlayer player, BlockHitResult hit) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != player || minecraft.screen != null || !ModList.get().isLoaded("touch_n_motion")) {
            return;
        }

        pendingBlockUse = hit.getBlockPos().immutable();
        pendingBlockUseLevel = player.level();
        pendingBlockUseTick = player.level().getGameTime();
    }

    /**
     * Whether the current world-container screen is tied to this exact clicked block.
     * Kept here rather than calling Touch'n Motion classes directly: that mod is optional.
     */
    public static boolean isCurrentContainerAt(AbstractClientPlayer player, BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player != minecraft.player || activeContainerPos == null
                || activeContainerLevel != player.level() || !activeContainerPos.equals(pos)) {
            return false;
        }
        return isActiveWorldContainer(minecraft.player, minecraft.screen);
    }

    private static boolean isActiveWorldContainer(LocalPlayer player, Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
            return false;
        }

        // InventoryScreen is also a container screen, but it is the player's own inventory.
        // Match the exact menu installed on the player; a stale/hidden screen must not keep a pose alive.
        return containerScreen.getMenu() == player.containerMenu
                && containerScreen.getMenu() != player.inventoryMenu;
    }

    private static void bindPendingBlockUse(LocalPlayer player) {
        BlockPos pos = pendingBlockUse;
        Object level = pendingBlockUseLevel;
        long tick = pendingBlockUseTick;
        pendingBlockUse = null;
        pendingBlockUseLevel = null;
        pendingBlockUseTick = Long.MIN_VALUE;
        activeContainerPos = null;
        activeContainerLevel = null;

        if (pos == null || level != player.level()
                || player.level().getGameTime() - tick < 0
                || player.level().getGameTime() - tick > 20) {
            return;
        }

        activeContainerPos = pos.immutable();
        activeContainerLevel = player.level();

        resolveTouchMotionApi();
        try {
            // Touch'n Motion only records a menu origin when useItemOn returned CONSUME.
            // Some container integrations open their screen while returning PASS; retain the
            // actual clicked block so ContainerSearch does not have to guess from a stale ray.
            if (clientHandsUsed != null) {
                clientHandsUsed.invoke(null, pos);
            }
            if (clientHandsMenuChanged != null) {
                clientHandsMenuChanged.invoke(null);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            logFailure(exception);
        }
    }

    private static void clearContainerPose(LocalPlayer player) {
        resolveTouchMotionApi();
        UUID uuid = player.getUUID();

        try {
            // Drop the remembered chest/barrel/shulker run itself, not just its visible arm slots.
            if (containerStatesForget != null && containerSearchStates != null) {
                containerStatesForget.invoke(containerSearchStates, uuid);
            }

            // Immediately clear Touch'n Motion's cached arm, torso and support transforms.
            if (interactionSuspend != null) {
                interactionSuspend.invoke(null, uuid);
            }

            // Keep Touch'n Motion's menu-position/network state in sync with the new screen.
            if (clientHandsMenuChanged != null) {
                clientHandsMenuChanged.invoke(null);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            logFailure(exception);
        }
    }

    private static void resolveTouchMotionApi() {
        if (lookupComplete) {
            return;
        }

        synchronized (TouchMotionSpatialGuiCompat.class) {
            if (lookupComplete) {
                return;
            }

            try {
                ClassLoader loader = TouchMotionSpatialGuiCompat.class.getClassLoader();

                Class<?> runtimeClass = Class.forName(
                        "strm.touchnmotion.interaction.InteractionRuntime", false, loader);
                interactionSuspend = runtimeClass.getMethod("suspend", UUID.class);

                Class<?> containerSearchClass = Class.forName(
                        "strm.touchnmotion.gesture.ContainerSearch", false, loader);
                Object containerSearch = containerSearchClass.getField("INSTANCE").get(null);

                Class<?> gestureClass = Class.forName(
                        "strm.touchnmotion.gesture.Gesture", false, loader);
                Field statesField = gestureClass.getDeclaredField("states");
                statesField.setAccessible(true);
                containerSearchStates = statesField.get(containerSearch);
                containerStatesForget = containerSearchStates.getClass().getMethod("forget", UUID.class);

                Class<?> clientHandsClass = Class.forName(
                        "strm.touchnmotion.net.ClientHands", false, loader);
                clientHandsMenuChanged = clientHandsClass.getMethod("menuChanged");
                clientHandsUsed = clientHandsClass.getMethod("used", BlockPos.class);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                logFailure(exception);
            } finally {
                lookupComplete = true;
            }
        }
    }

    private static void logFailure(Throwable exception) {
        if (lookupFailed) {
            return;
        }
        lookupFailed = true;
        LOGGER.warn("[Mod Compat] Could not reset Touch'n Motion's container pose on a screen change.", exception);
    }
}
