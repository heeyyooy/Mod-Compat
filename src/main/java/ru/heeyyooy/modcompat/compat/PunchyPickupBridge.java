package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/**
 * Bridges successful Interactic pickups to Punchy's normal main-hand use animation
 * without a compile-time dependency on Punchy.
 */
public final class PunchyPickupBridge {
    private static volatile boolean lookupComplete;
    private static Method useMethod;
    private static Method clipForMethod;
    private static Method playClipMethod;
    private static Method namedClipMethod;
    private static Method handMethod;
    private static Method priorityMethod;
    private static Method protectMethod;

    private PunchyPickupBridge() {
    }

    public static void onServerConfirmedPickup(int collectorEntityId) {
        if (!ModList.get().isLoaded("interactic") || !ModList.get().isLoaded("punchy")) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.getId() != collectorEntityId) {
            return;
        }

        resolvePunchyApi();
        if (useMethod == null) {
            return;
        }

        try {
            ItemStack mainHand = minecraft.player.getMainHandItem();
            if (mainHand.has(DataComponents.FOOD) && playFoodUseClip(mainHand)) {
                return;
            }

            // Non-food items keep Punchy's normal API input path unchanged.
            // Food items use the resolved "use" clip above at a priority that can
            // replace the consume animation already occupying Punchy's main-hand layer.
            useMethod.invoke(null, true);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Both mods are optional; never let a compatibility hook break packet handling.
        }
    }

    private static boolean playFoodUseClip(ItemStack stack) {
        if (clipForMethod == null || playClipMethod == null || namedClipMethod == null
                || handMethod == null || priorityMethod == null || protectMethod == null) {
            return false;
        }

        try {
            // Ask Punchy which first-person "use" clip it resolved for this exact stack.
            // This preserves the active resource pack, Mix Packs and item-specific rules.
            Object resolved = clipForMethod.invoke(null, stack, true, "use");
            if (!(resolved instanceof String clip) || clip.isBlank()) {
                return false;
            }

            Object request = namedClipMethod.invoke(null, clip);
            request = handMethod.invoke(request, true);
            request = priorityMethod.invoke(request, 90);
            request = protectMethod.invoke(request, true);

            // CLIP_TWO_HANDED (90) outranks Punchy's normal use/consume layer (80).
            // Protect prevents the active food-consume animation from immediately
            // taking the main-hand layer back before this one-shot interaction finishes.
            playClipMethod.invoke(null, "modcompat", request);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    private static void resolvePunchyApi() {
        if (lookupComplete) {
            return;
        }

        synchronized (PunchyPickupBridge.class) {
            if (lookupComplete) {
                return;
            }

            try {
                ClassLoader loader = PunchyPickupBridge.class.getClassLoader();
                Class<?> api = Class.forName("punchy.api.PunchyApi", false, loader);

                useMethod = api.getMethod("use", boolean.class);

                // Punchy API v3 (Punchy! 3.2b): resolve the current pack's use clip,
                // then request that clip directly so it can win against a food-consume clip.
                clipForMethod = api.getMethod("clipFor", Object.class, boolean.class, String.class);
                Class<?> clipRequest = Class.forName("punchy.api.PunchyApi$ClipRequest", false, loader);
                namedClipMethod = clipRequest.getMethod("named", String.class);
                handMethod = clipRequest.getMethod("hand", boolean.class);
                priorityMethod = clipRequest.getMethod("priority", int.class);
                protectMethod = clipRequest.getMethod("protect", boolean.class);
                playClipMethod = api.getMethod("playClip", String.class, clipRequest);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Punchy API v1/v2 builds still get the use(true) fallback where available.
                clipForMethod = null;
                playClipMethod = null;
                namedClipMethod = null;
                handMethod = null;
                priorityMethod = null;
                protectMethod = null;
            } finally {
                lookupComplete = true;
            }
        }
    }
}
