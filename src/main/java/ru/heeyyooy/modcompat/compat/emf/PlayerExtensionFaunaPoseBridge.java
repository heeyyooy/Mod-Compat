package ru.heeyyooy.modcompat.compat.emf;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Transfers FAUNA's already-computed rider pose to the actual vanilla parts
 * rendered by EMF. The transfer brackets EMFModelPartRoot.animate(), so it
 * happens after PlayerModel.setupAnim() has run and after CEM has evaluated
 * its animation expressions, but before the model parts are rendered.
 *
 * EMFAnimationHook is an abstract class in EMF 3.3.17, not an interface;
 * it cannot be registered through java.lang.reflect.Proxy.
 */
public final class PlayerExtensionFaunaPoseBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String FAUNA_PAUSE_HOST =
            "net.magister.liberanimalium.interop.ForeignModels";
    private static final String EMF_STATE_CLASS =
            "traben.entity_model_features.models.animation.state.EMFState";

    private static final PartBinding[] PART_BINDINGS = {
            new PartBinding(new String[]{"head"}, "head", true),
            new PartBinding(new String[]{"body"}, "body", true),
            new PartBinding(new String[]{"right_arm"}, "rightArm", true),
            new PartBinding(new String[]{"left_arm"}, "leftArm", true),
            new PartBinding(new String[]{"right_leg"}, "rightLeg", true),
            new PartBinding(new String[]{"left_leg"}, "leftLeg", true),

            // FAUNA copies the six rider transforms to these skin overlays.
            new PartBinding(new String[]{"headwear", "hat"}, "hat", false),
            new PartBinding(new String[]{"jacket"}, "jacket", false),
            new PartBinding(new String[]{"right_sleeve", "rightSleeve"}, "rightSleeve", false),
            new PartBinding(new String[]{"left_sleeve", "leftSleeve"}, "leftSleeve", false),
            new PartBinding(new String[]{"right_pants", "rightPants"}, "rightPants", false),
            new PartBinding(new String[]{"left_pants", "leftPants"}, "leftPants", false)
    };

    private static final ThreadLocal<Deque<PoseFrame>> POSE_FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static volatile PlayerModelAccess playerModelAccess;
    private static volatile Method emfStateMethod;
    private static volatile boolean pauseBypassLogged;
    private static volatile boolean poseSyncLogged;
    private static volatile boolean poseWarningLogged;

    private PlayerExtensionFaunaPoseBridge() {
    }

    /**
     * Skips only FAUNA's own EMF pause predicate for the local player riding
     * a Book of Dragons dragon. Other EMF pause predicates still execute.
     */
    public static boolean shouldIgnoreFaunaPauseCondition(Object pauseCondition, Object emfEntity) {
        if (!isFaunaPauseCondition(pauseCondition)
                || !(emfEntity instanceof net.minecraft.world.entity.player.Player entity)) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null
                || !entity.getUUID().equals(minecraft.player.getUUID())
                || !DragonFlightState.isRidingBookOfDragonsDragon()) {
            return false;
        }

        if (!pauseBypassLogged) {
            pauseBypassLogged = true;
            LOGGER.info("[Mod Compat] Ignoring only FAUNA's EMF pause predicate for the local Book of Dragons rider.");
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
            // Fall back to the generated lambda class name.
        }

        return pauseCondition.getClass().getName().startsWith(FAUNA_PAUSE_HOST + "$$Lambda");
    }

    /**
     * Called at the head of EMFModelPartRoot.animate(). EMFState already points
     * to the entity being rendered, and PlayerModel.setupAnim() has completed.
     */
    public static void beginAnimation(Object emfRoot) {
        PoseFrame frame = new PoseFrame(emfRoot);
        POSE_FRAMES.get().push(frame);

        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (emfRoot == null || minecraft.player == null
                    || !DragonFlightState.isRidingBookOfDragonsDragon()) {
                return;
            }

            Object state = getCurrentEmfState();
            if (state == null
                    || Boolean.TRUE.equals(invokeNoArgs(state, "isFirstPersonHand"))) {
                return;
            }

            Object stateUuid = invokeNoArgs(state, "uuid");
            if (!(stateUuid instanceof UUID uuid) || !uuid.equals(minecraft.player.getUUID())) {
                return;
            }

            Object partsObject = invokeNoArgs(emfRoot, "getAllVanillaPartsByNameEMF");
            if (!(partsObject instanceof Map<?, ?> emfParts)) {
                return;
            }

            PlayerModelAccess access = getPlayerModelAccess(minecraft.player.getClass().getClassLoader());
            Object renderer = access.rendererMethod.invoke(
                    minecraft.getEntityRenderDispatcher(),
                    (Entity) minecraft.player
            );
            if (renderer == null) {
                return;
            }

            Object liveModel = access.modelField.get(renderer);
            if (liveModel == null) {
                return;
            }

            // Do not copy vanilla boat/riding transforms. FAUNA sets this flag
            // only after RiderAnimator.apply() has successfully written its pose.
            if (!Boolean.TRUE.equals(access.riderPosedMethod.invoke(liveModel))) {
                warnPose("The live PlayerRenderer model was not marked as FAUNA-rider-posed; EMF pose transfer was skipped. Model: "
                        + liveModel.getClass().getName(), null);
                return;
            }

            List<PartPoseSnapshot> resolved = new ArrayList<>(PART_BINDINGS.length);
            for (PartBinding binding : PART_BINDINGS) {
                ModelPart source = (ModelPart) access.partFields.get(binding.sourceField).get(liveModel);
                ModelPart target = findTargetPart(emfParts, binding.emfNames);

                if (source == null || target == null) {
                    if (binding.required) {
                        warnPose("EMF's player model is missing a required CEM part for FAUNA pose transfer: "
                                + binding.emfNames[0], null);
                        return;
                    }
                    continue;
                }

                resolved.add(new PartPoseSnapshot(target, source));
            }

            // All mandatory parts are resolved before any EMF part is modified.
            frame.parts.addAll(resolved);
            for (PartPoseSnapshot snapshot : frame.parts) {
                snapshot.applyRiderPose();
            }

            if (!poseSyncLogged) {
                poseSyncLogged = true;
                LOGGER.info("[Mod Compat] Transferred FAUNA's active dragon-rider pose to EMF's rendered player parts, including skin overlays; CEM face children remain animated.");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            frame.parts.clear();
            warnPose("Could not transfer FAUNA's dragon-rider pose to EMF's rendered player model.", exception);
        }
    }

    /**
     * Called at the return of EMFModelPartRoot.animate(), after the CEM handler
     * has run. Reapplying FAUNA's pose here prevents CEM's boat-like sitting
     * transforms from replacing the dragon-specific pose.
     */
    public static void endAnimation(Object emfRoot) {
        Deque<PoseFrame> frames = POSE_FRAMES.get();
        if (frames.isEmpty()) {
            POSE_FRAMES.remove();
            return;
        }

        PoseFrame frame = frames.pop();
        try {
            if (frame.root == emfRoot) {
                for (PartPoseSnapshot snapshot : frame.parts) {
                    snapshot.applyRiderPose();
                }
            } else {
                warnPose("EMF player pose transfer ended on a different model root than it began.", null);
            }
        } catch (RuntimeException | LinkageError exception) {
            warnPose("Could not reapply FAUNA's dragon-rider pose after EMF CEM animation.", exception);
        } finally {
            if (frames.isEmpty()) {
                POSE_FRAMES.remove();
            }
        }
    }

    private static ModelPart findTargetPart(Map<?, ?> parts, String[] names) {
        for (String name : names) {
            Object value = parts.get(name);
            if (value instanceof ModelPart modelPart) {
                return modelPart;
            }
        }
        return null;
    }

    private static Object getCurrentEmfState() throws ReflectiveOperationException {
        Method method = emfStateMethod;
        if (method == null) {
            synchronized (PlayerExtensionFaunaPoseBridge.class) {
                method = emfStateMethod;
                if (method == null) {
                    ClassLoader loader = PlayerExtensionFaunaPoseBridge.class.getClassLoader();
                    Class<?> stateClass = Class.forName(EMF_STATE_CLASS, false, loader);
                    method = stateClass.getMethod("state");
                    emfStateMethod = method;
                }
            }
        }
        return method.invoke(null);
    }

    private static PlayerModelAccess getPlayerModelAccess(ClassLoader loader)
            throws ReflectiveOperationException {
        PlayerModelAccess cached = playerModelAccess;
        if (cached != null) {
            return cached;
        }

        synchronized (PlayerExtensionFaunaPoseBridge.class) {
            if (playerModelAccess != null) {
                return playerModelAccess;
            }

            Class<?> dispatcherClass = Class.forName(
                    "net.minecraft.client.renderer.entity.EntityRenderDispatcher",
                    false,
                    loader
            );
            Method rendererMethod = dispatcherClass.getMethod("getRenderer", Entity.class);

            Class<?> rendererType = Class.forName(
                    "net.minecraft.client.renderer.entity.LivingEntityRenderer",
                    false,
                    loader
            );
            Field modelField = findField(rendererType, "model");

            Class<?> modelType = Class.forName(
                    "net.minecraft.client.model.PlayerModel",
                    false,
                    loader
            );
            String[] sourceFields = {
                    "head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg",
                    "hat", "jacket", "rightSleeve", "leftSleeve", "rightPants", "leftPants"
            };
            java.util.Map<String, Field> partFields = new java.util.HashMap<>();
            for (String fieldName : sourceFields) {
                partFields.put(fieldName, findField(modelType, fieldName));
            }

            Method riderPosedMethod = modelType.getMethod("liberanimalium$riderPosed");
            playerModelAccess = new PlayerModelAccess(
                    rendererMethod,
                    modelField,
                    partFields,
                    riderPosedMethod
            );
            return playerModelAccess;
        }
    }

    private static Field findField(Class<?> type, String fieldName) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Continue through the superclass chain.
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + fieldName);
    }

    private static Object invokeNoArgs(Object target, String methodName) throws ReflectiveOperationException {
        return target.getClass().getMethod(methodName).invoke(target);
    }

    private static void warnPose(String message, Throwable exception) {
        if (poseWarningLogged) {
            return;
        }
        poseWarningLogged = true;
        if (exception == null) {
            LOGGER.warn("[Mod Compat] {}", message);
        } else {
            LOGGER.warn("[Mod Compat] {}", message, exception);
        }
    }

    private static final class PlayerModelAccess {
        private final Method rendererMethod;
        private final Field modelField;
        private final Map<String, Field> partFields;
        private final Method riderPosedMethod;

        private PlayerModelAccess(
                Method rendererMethod,
                Field modelField,
                Map<String, Field> partFields,
                Method riderPosedMethod
        ) {
            this.rendererMethod = rendererMethod;
            this.modelField = modelField;
            this.partFields = partFields;
            this.riderPosedMethod = riderPosedMethod;
        }
    }

    private static final class PartBinding {
        private final String[] emfNames;
        private final String sourceField;
        private final boolean required;

        private PartBinding(String[] emfNames, String sourceField, boolean required) {
            this.emfNames = emfNames;
            this.sourceField = sourceField;
            this.required = required;
        }
    }

    private static final class PoseFrame {
        private final Object root;
        private final List<PartPoseSnapshot> parts = new ArrayList<>();

        private PoseFrame(Object root) {
            this.root = root;
        }
    }

    private static final class PartPoseSnapshot {
        private final ModelPart target;
        private final PartPose pose;
        private final float xScale;
        private final float yScale;
        private final float zScale;
        private final boolean visible;
        private final boolean skipDraw;

        private PartPoseSnapshot(ModelPart target, ModelPart source) {
            this.target = target;
            this.pose = source.storePose();
            this.xScale = source.xScale;
            this.yScale = source.yScale;
            this.zScale = source.zScale;
            this.visible = source.visible;
            this.skipDraw = source.skipDraw;
        }

        private void applyRiderPose() {
            target.loadPose(pose);
            target.xScale = xScale;
            target.yScale = yScale;
            target.zScale = zScale;
            target.visible = visible;
            target.skipDraw = skipDraw;
        }
    }
}
