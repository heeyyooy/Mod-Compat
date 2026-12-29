package ru.heeyyooy.modcompat.compat.emf;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.player.Player;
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
import java.util.Set;
import java.util.UUID;

/**
 * Lets the local player's EMF CEM animations run through FAUNA's rider-pose pause,
 * while restoring the vanilla player-part transforms after the CEM pass.
 *
 * Player Extension X's player_face.jpm is a child model attached to the "head"
 * inside player.jem; it is not an independent EMFModelPartRoot. The eye, pupil,
 * blink and eyelid parts are custom child parts, so they are intentionally not
 * restored with the six vanilla player parts.
 *
 * FAUNA registers its pause predicate through EMFAnimationApi.registerPauseCondition.
 * We skip only that ForeignModels predicate for the mounted local player. Other
 * pause predicates (including Mod Compat's Spell Engine RELEASE coordination) remain
 * authoritative.
 */
public final class PlayerExtensionFaunaPoseBridge {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String FAUNA_PAUSE_HOST =
            "net.magister.liberanimalium.interop.ForeignModels";

    private static final Set<String> REQUIRED_PLAYER_PARTS = Set.of(
            "head", "body", "right_arm", "left_arm", "right_leg", "left_leg"
    );

    private static final ThreadLocal<Deque<PoseFrame>> POSE_FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static volatile boolean registrationAttempted;
    private static volatile boolean registrationWarningLogged;
    private static volatile boolean snapshotWarningLogged;
    private static volatile boolean bypassLogged;
    private static volatile boolean snapshotLogged;

    private PlayerExtensionFaunaPoseBridge() {
    }

    /**
     * Registers an EMF animation hook to preserve the FAUNA pose around CEM evaluation.
     * EMF and FAUNA remain optional dependencies.
     */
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
                LOGGER.info("[Mod Compat] Registered Player Extension X / FAUNA CEM pose-preservation hook.");
            } else {
                warnRegistration("EMF rejected the Player Extension X / FAUNA animation hook.", null);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnRegistration("Could not register the Player Extension X / FAUNA animation hook.", exception);
        }
    }

    /**
     * Returns true only for FAUNA's own pause predicate and the local player while
     * mounted on a Book of Dragons dragon. Every other EMF pause condition is untouched.
     */
    public static boolean shouldIgnoreFaunaPauseCondition(Object pauseCondition, Object emfEntity) {
        if (!isFaunaPauseCondition(pauseCondition) || !(emfEntity instanceof Player entity)) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null
                || !entity.getUUID().equals(minecraft.player.getUUID())
                || !DragonFlightState.isRidingBookOfDragonsDragon()) {
            return false;
        }

        if (!bypassLogged) {
            bypassLogged = true;
            LOGGER.info("[Mod Compat] Ignoring FAUNA's EMF pause predicate for the local Book of Dragons rider; other pause predicates remain enabled.");
        }
        return true;
    }

    private static boolean isFaunaPauseCondition(Object pauseCondition) {
        if (pauseCondition == null) {
            return false;
        }

        try {
            if (FAUNA_PAUSE_HOST.equals(pauseCondition.getClass().getNestHost().getName())) {
                return true;
            }
        } catch (LinkageError | RuntimeException ignored) {
            // Fall back to the generated lambda class name on older JVM implementations.
        }

        return pauseCondition.getClass().getName().startsWith(FAUNA_PAUSE_HOST + "$$Lambda");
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
                    restoreVanillaPlayerPose();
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
            Minecraft minecraft = Minecraft.getInstance();
            if (context == null
                    || minecraft.player == null
                    || !DragonFlightState.isRidingBookOfDragonsDragon()) {
                return;
            }

            Object state = invokeNoArgs(context, "activeState");
            if (state == null) {
                return;
            }

            // EMF 3.3.17's EMFEntityRenderState has no isClientPlayer() method.
            // Identify the local player through the render state's UUID instead.
            Object uuid = invokeNoArgs(state, "uuid");
            if (!(uuid instanceof UUID entityId) || !entityId.equals(minecraft.player.getUUID())
                    || Boolean.TRUE.equals(invokeNoArgs(state, "isFirstPersonHand"))) {
                return;
            }

            Object root = invokeNoArgs(context, "animatingModelRoot");
            if (root == null) {
                return;
            }

            Object partsObject = invokeNoArgs(root, "getAllVanillaPartsByNameEMF");
            if (!(partsObject instanceof Map<?, ?> parts)
                    || !parts.keySet().containsAll(REQUIRED_PLAYER_PARTS)) {
                return;
            }

            IdentityHashMap<ModelPart, Boolean> seen = new IdentityHashMap<>();
            for (Object value : parts.values()) {
                if (value instanceof ModelPart part && seen.put(part, Boolean.TRUE) == null) {
                    frame.parts.add(new PartPoseSnapshot(part));
                }
            }

            if (frame.parts.size() < REQUIRED_PLAYER_PARTS.size()) {
                frame.parts.clear();
                return;
            }

            if (!snapshotLogged) {
                snapshotLogged = true;
                LOGGER.info("[Mod Compat] Preserving FAUNA's six-part rider pose around Player Extension X CEM animation.");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            frame.parts.clear();
            warnSnapshot(exception);
        }
    }

    private static void restoreVanillaPlayerPose() {
        Deque<PoseFrame> frames = POSE_FRAMES.get();
        if (frames.isEmpty()) {
            POSE_FRAMES.remove();
            return;
        }

        PoseFrame frame = frames.pop();
        try {
            for (PartPoseSnapshot part : frame.parts) {
                part.restore();
            }
        } catch (RuntimeException | LinkageError exception) {
            warnSnapshot(exception);
        } finally {
            if (frames.isEmpty()) {
                POSE_FRAMES.remove();
            }
        }
    }

    private static Object invokeNoArgs(Object target, String methodName) throws ReflectiveOperationException {
        return target.getClass().getMethod(methodName).invoke(target);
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

    private static void warnSnapshot(Throwable exception) {
        if (snapshotWarningLogged) {
            return;
        }
        snapshotWarningLogged = true;
        LOGGER.warn("[Mod Compat] Could not preserve FAUNA's mounted player pose around the CEM animation pass.", exception);
    }

    private static final class PoseFrame {
        private final List<PartPoseSnapshot> parts = new ArrayList<>();
    }

    private static final class PartPoseSnapshot {
        private final ModelPart part;
        private final PartPose pose;
        private final boolean visible;
        private final boolean skipDraw;

        private PartPoseSnapshot(ModelPart part) {
            this.part = part;
            this.pose = part.storePose();
            this.visible = part.visible;
            this.skipDraw = part.skipDraw;
        }

        private void restore() {
            part.loadPose(pose);
            part.visible = visible;
            part.skipDraw = skipDraw;
        }
    }
}
