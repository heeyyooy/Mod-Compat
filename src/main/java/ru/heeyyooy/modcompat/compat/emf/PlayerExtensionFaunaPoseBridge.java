package ru.heeyyooy.modcompat.compat.emf;

import com.mojang.logging.LogUtils;
import net.minecraft.client.model.geom.ModelPart;
import org.slf4j.Logger;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Preserves FAUNA's mounted PlayerModel pose around EMF's CEM animation pass.
 *
 * FAUNA applies the rider pose during PlayerModel.setupAnim. EMF evaluates the resource-pack
 * animation later, while rendering the model, and can overwrite those same vanilla parts.
 * We snapshot and restore only EMF's vanilla-player-part map. Custom child parts such as
 * Player Extension X's player_face.jpm eyes, pupils and eyelids are not in that map, so their
 * own expressions, eye tracking and blinks continue to animate normally.
 *
 * EMF is an optional dependency; access to its current render state and model root is reflective.
 */
public final class PlayerExtensionFaunaPoseBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String EMF_STATE_CLASS =
            "traben.entity_model_features.models.animation.state.EMFState";

    private static final Set<String> REQUIRED_PLAYER_PARTS = Set.of(
            "head", "body", "right_arm", "left_arm", "right_leg", "left_leg"
    );

    private static final ThreadLocal<Deque<PoseFrame>> POSE_FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static volatile boolean warningLogged;

    private PlayerExtensionFaunaPoseBridge() {
    }

    /** Called immediately before EMF evaluates the current model's CEM expressions. */
    public static void captureVanillaPlayerPose(Object emfModelRoot) {
        PoseFrame frame = new PoseFrame();
        POSE_FRAMES.get().push(frame);

        try {
            if (emfModelRoot == null || !DragonFlightState.isRidingBookOfDragonsDragon()) {
                return;
            }

            Object state = currentEmfState(emfModelRoot);
            if (state == null
                    || !Boolean.TRUE.equals(invokeNoArgs(state, "isClientPlayer"))
                    || Boolean.TRUE.equals(invokeNoArgs(state, "isFirstPersonHand"))) {
                return;
            }

            Object partsObject = invokeNoArgs(emfModelRoot, "getAllVanillaPartsByNameEMF");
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
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            frame.parts.clear();
            warn("Could not snapshot the vanilla player pose before EMF animation; this render pass will retain its default behavior.", exception);
        }
    }

    /** Called after EMF has completed its CEM expressions for the current model root. */
    public static void restoreVanillaPlayerPose() {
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
            warn("Could not restore FAUNA's mounted player pose after EMF animation.", exception);
        } finally {
            if (frames.isEmpty()) {
                POSE_FRAMES.remove();
            }
        }
    }

    private static Object currentEmfState(Object emfModelRoot) throws ReflectiveOperationException {
        ClassLoader loader = emfModelRoot.getClass().getClassLoader();
        Class<?> stateClass = Class.forName(EMF_STATE_CLASS, false, loader);
        Method stateMethod = stateClass.getMethod("state");
        return stateMethod.invoke(null);
    }

    private static Object invokeNoArgs(Object target, String methodName) throws ReflectiveOperationException {
        return target.getClass().getMethod(methodName).invoke(target);
    }

    private static void warn(String message, Throwable exception) {
        if (warningLogged) {
            return;
        }
        warningLogged = true;
        LOGGER.warn("[Mod Compat] {}", message, exception);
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
