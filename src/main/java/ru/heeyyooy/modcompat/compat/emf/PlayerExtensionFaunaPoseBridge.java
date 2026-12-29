package ru.heeyyooy.modcompat.compat.emf;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps FAUNA's mounted PlayerModel pose while allowing EMF CEM child-part animations
 * (including Player Extension X's player_face.jpm) to continue running.
 *
 * FAUNA writes the rider pose during PlayerModel.setupAnim. EMF evaluates the resource-pack
 * animation later, while rendering the model, and can overwrite the same vanilla body parts.
 * The EMF animation hook snapshots only the vanilla PlayerModel parts before CEM evaluation,
 * then restores those transforms after it. Custom child parts such as pupils and eyelids are
 * not part of EMF's vanilla-parts map, so their expressions, eye tracking and blinks remain active.
 *
 * This bridge uses reflection because EMF and FAUNA are optional runtime dependencies.
 */
public final class PlayerExtensionFaunaPoseBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ThreadLocal<Deque<PoseFrame>> POSE_FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static volatile boolean registrationAttempted;
    private static volatile boolean registrationWarningLogged;

    private PlayerExtensionFaunaPoseBridge() {
    }

    /** Registers the optional EMF hook when both EMF and FAUNA are installed. */
    public static void register() {
        if (registrationAttempted) {
            return;
        }
        registrationAttempted = true;

        if (!ModList.get().isLoaded("entity_model_features")
                || !ModList.get().isLoaded("faunaengine")
                || !ModList.get().isLoaded("bookofdragons")) {
            return;
        }

        try {
            ClassLoader loader = PlayerExtensionFaunaPoseBridge.class.getClassLoader();
            Class<?> api = Class.forName(
                    "traben.entity_model_features.EMFAnimationApi",
                    false,
                    loader
            );
            Class<?> hookType = Class.forName(
                    "traben.entity_model_features.EMFAnimationApi$EMFAnimationHook",
                    false,
                    loader
            );

            Object hook = Proxy.newProxyInstance(
                    hookType.getClassLoader(),
                    new Class<?>[]{hookType},
                    new AnimationHook()
            );

            Method registerHook = api.getMethod("registerAnimationHook", hookType);
            Object accepted = registerHook.invoke(null, hook);
            if (Boolean.TRUE.equals(accepted)) {
                LOGGER.info(
                        "[Mod Compat] Registered EMF / FAUNA rider-pose bridge. "
                                + "Mounted vanilla body transforms are preserved while CEM face parts keep animating."
                );
            } else {
                warnRegistration("EMF did not accept the FAUNA rider-pose animation hook.", null);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnRegistration(
                    "Could not register the EMF / FAUNA rider-pose bridge; default animation behavior is retained.",
                    exception
            );
        }
    }

    private static final class AnimationHook implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            return switch (method.getName()) {
                case "onAnimationStart" -> {
                    beginFrame(args == null || args.length == 0 ? null : args[0]);
                    yield Boolean.TRUE;
                }
                case "onAnimationEnd" -> {
                    endFrame();
                    yield null;
                }
                case "onBipedPoseCopyStart" -> Boolean.TRUE;
                case "onBipedPoseCopyEnd" -> null;
                case "toString" -> "ModCompatPlayerExtensionFaunaPoseHook";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == (args == null || args.length == 0 ? null : args[0]);
                default -> null;
            };
        }
    }

    private static void beginFrame(Object context) {
        PoseFrame frame = new PoseFrame();
        POSE_FRAMES.get().push(frame);

        try {
            if (context == null || !DragonFlightState.isRidingBookOfDragonsDragon()) {
                return;
            }

            Object state = invokeNoArgs(context, "activeState");
            if (state == null
                    || !Boolean.TRUE.equals(invokeNoArgs(state, "isClientPlayer"))
                    || Boolean.TRUE.equals(invokeNoArgs(state, "isFirstPersonHand"))) {
                return;
            }

            Object root = invokeNoArgs(context, "animatingModelRoot");
            if (root == null) {
                return;
            }

            Object partsObject = invokeNoArgs(root, "getAllVanillaPartsByNameEMF");
            if (!(partsObject instanceof Map<?, ?> parts) || parts.size() < 6) {
                return;
            }

            IdentityHashMap<ModelPart, Boolean> seen = new IdentityHashMap<>();
            for (Object value : parts.values()) {
                if (value instanceof ModelPart part && seen.put(part, Boolean.TRUE) == null) {
                    frame.parts.add(new PartPoseSnapshot(part));
                }
            }

            // A PlayerModel root must contain the six humanoid base parts. If the model map
            // was not the expected player model, leave it untouched rather than restoring
            // a partial pose on an unrelated entity model.
            if (frame.parts.size() < 6) {
                frame.parts.clear();
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            frame.parts.clear();
            warnRegistration(
                    "Could not snapshot the vanilla player parts before EMF animation; leaving that render pass unchanged.",
                    exception
            );
        }
    }

    private static void endFrame() {
        Deque<PoseFrame> frames = POSE_FRAMES.get();
        if (frames.isEmpty()) {
            return;
        }

        PoseFrame frame = frames.pop();
        try {
            for (PartPoseSnapshot part : frame.parts) {
                part.restore();
            }
        } catch (RuntimeException | LinkageError exception) {
            warnRegistration(
                    "Could not restore FAUNA's mounted player pose after EMF animation.",
                    exception
            );
        } finally {
            if (frames.isEmpty()) {
                POSE_FRAMES.remove();
            }
        }
    }

    private static Object invokeNoArgs(Object target, String methodName) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(methodName);
        return method.invoke(target);
    }

    private static void warnRegistration(String message, Throwable exception) {
        if (registrationWarningLogged) {
            return;
        }
        registrationWarningLogged = true;
        if (exception == null) {
            LOGGER.warn("[Mod Compat] {}", message);
        } else {
            LOGGER.warn("[Mod Compat] {}", message, exception);
        }
    }

    private static final class PoseFrame {
        private final List<PartPoseSnapshot> parts = new ArrayList<>();
    }

    private static final class PartPoseSnapshot {
        private final ModelPart part;
        private final float x;
        private final float y;
        private final float z;
        private final float xRot;
        private final float yRot;
        private final float zRot;

        private PartPoseSnapshot(ModelPart part) {
            this.part = part;
            this.x = part.x;
            this.y = part.y;
            this.z = part.z;
            this.xRot = part.xRot;
            this.yRot = part.yRot;
            this.zRot = part.zRot;
        }

        private void restore() {
            part.setPos(x, y, z);
            part.xRot = xRot;
            part.yRot = yRot;
            part.zRot = zRot;
        }
    }
}
