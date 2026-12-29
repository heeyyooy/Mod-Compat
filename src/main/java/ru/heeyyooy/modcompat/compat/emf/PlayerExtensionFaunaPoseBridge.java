package ru.heeyyooy.modcompat.compat.emf;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import ru.heeyyooy.modcompat.compat.DragonFlightState;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Copies FAUNA's live PlayerModel rider transforms to EMF's separate CEM model
 * before EMF evaluates the resource-pack animations, then restores those same
 * transforms after the animation pass.
 *
 * EMFModelPartVanilla is a separate copy of the vanilla model parts, not the same
 * ModelPart instances that FAUNA modifies in PlayerModelRiderPoseMixin. Restoring
 * the PlayerRenderer model therefore cannot affect the parts that EMF renders.
 *
 * Player Extension X's player_face.jpm is attached beneath the CEM head. We restore
 * only the six top-level humanoid parts, so face children (eyes, pupils, eyelids
 * and blinks) remain animated.
 */
public final class PlayerExtensionFaunaPoseBridge {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String FAUNA_PAUSE_HOST =
            "net.magister.liberanimalium.interop.ForeignModels";

    private static final String[] PLAYER_PART_NAMES = {
            "head", "body", "right_arm", "left_arm", "right_leg", "left_leg"
    };

    private static final ThreadLocal<Deque<PoseFrame>> POSE_FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static volatile boolean registrationAttempted;
    private static volatile boolean registrationWarningLogged;
    private static volatile boolean poseWarningLogged;
    private static volatile boolean bypassLogged;
    private static volatile boolean poseSyncLogged;

    private static volatile PlayerModelAccess playerModelAccess;

    private PlayerExtensionFaunaPoseBridge() {
    }

    /** Registers an EMF animation hook when EMF, FAUNA and Book of Dragons are present. */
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
                LOGGER.info("[Mod Compat] Registered Player Extension X / FAUNA EMF rider-pose synchronization.");
            } else {
                warnRegistration("EMF rejected the Player Extension X / FAUNA animation hook.", null);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnRegistration("Could not register the Player Extension X / FAUNA animation hook.", exception);
        }
    }

    /**
     * Skips only FAUNA's own animation-pause predicate for the local player riding
     * a Book of Dragons dragon. All other EMF pause conditions remain active.
     */
    public static boolean shouldIgnoreFaunaPauseCondition(Object pauseCondition, Object emfEntity) {
        if (!isFaunaPauseCondition(pauseCondition)
                || !(emfEntity instanceof traben.entity_model_features.utils.EMFEntity)) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !DragonFlightState.isRidingBookOfDragonsDragon()) {
            return false;
        }

        try {
            Object entityUuid = invokeNoArgs(emfEntity, "getUuid");
            if (!(entityUuid instanceof UUID uuid) || !uuid.equals(minecraft.player.getUUID())) {
                // Some EMFEntity versions expose the UUID through getUUID().
                entityUuid = invokeNoArgs(emfEntity, "getUUID");
                if (!(entityUuid instanceof UUID fallbackUuid)
                        || !fallbackUuid.equals(minecraft.player.getUUID())) {
                    return false;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            warnPose("Could not identify the EMF entity for FAUNA's pause condition.", exception);
            return false;
        }

        if (!bypassLogged) {
            bypassLogged = true;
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

    private static final class AnimationHook implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            return switch (method.getName()) {
                case "onAnimationStart" -> {
                    beginFrame(args == null || args.length == 0 ? null : args[0]);
                    yield Boolean.TRUE; // EMF continues into the CEM animation handler.
                }
                case "onAnimationEnd" -> {
                    restoreEmfPlayerPose();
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
            if (state == null
                    || Boolean.TRUE.equals(invokeNoArgs(state, "isFirstPersonHand"))) {
                return;
            }

            Object stateUuid = invokeNoArgs(state, "uuid");
            if (!(stateUuid instanceof UUID uuid) || !uuid.equals(minecraft.player.getUUID())) {
                return;
            }

            Object root = invokeNoArgs(context, "animatingModelRoot");
            if (root == null) {
                return;
            }

            Object partsObject = invokeNoArgs(root, "getAllVanillaPartsByNameEMF");
            if (!(partsObject instanceof Map<?, ?> emfParts)) {
                return;
            }

            ModelPart[] liveParts = getLivePlayerModelParts(minecraft);
            if (liveParts == null || liveParts.length != PLAYER_PART_NAMES.length) {
                return;
            }

            for (int i = 0; i < PLAYER_PART_NAMES.length; i++) {
                Object targetObject = emfParts.get(PLAYER_PART_NAMES[i]);
                if (!(targetObject instanceof ModelPart target) || liveParts[i] == null) {
                    frame.parts.clear();
                    return;
                }

                PartPoseSnapshot snapshot = new PartPoseSnapshot(target, liveParts[i]);
                frame.parts.add(snapshot);
                snapshot.applyRiderPoseToEmfPart();
            }

            if (!poseSyncLogged) {
                poseSyncLogged = true;
                LOGGER.info("[Mod Compat] Copied FAUNA's live PlayerModel pose into EMF's six CEM humanoid parts; face child animations remain active.");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            frame.parts.clear();
            warnPose("Could not copy FAUNA's live PlayerModel transforms to EMF's CEM model.", exception);
        }
    }

    private static ModelPart[] getLivePlayerModelParts(Minecraft minecraft)
            throws ReflectiveOperationException {
        PlayerModelAccess access = getPlayerModelAccess(minecraft.player.getClass().getClassLoader());
        Object renderer = access.rendererMethod.invoke(
                minecraft.getEntityRenderDispatcher(),
                (Entity) minecraft.player
        );
        if (renderer == null) {
            return null;
        }

        Object model = access.modelField.get(renderer);
        if (model == null) {
            return null;
        }

        ModelPart[] result = new ModelPart[PLAYER_PART_NAMES.length];
        for (int i = 0; i < result.length; i++) {
            result[i] = (ModelPart) access.partFields[i].get(model);
        }
        return result;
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
                    "net.minecraft.client.model.HumanoidModel",
                    false,
                    loader
            );
            Field[] partFields = new Field[]{
                    findField(modelType, "head"),
                    findField(modelType, "body"),
                    findField(modelType, "rightArm"),
                    findField(modelType, "leftArm"),
                    findField(modelType, "rightLeg"),
                    findField(modelType, "leftLeg")
            };

            playerModelAccess = new PlayerModelAccess(rendererMethod, modelField, partFields);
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

    private static void restoreEmfPlayerPose() {
        Deque<PoseFrame> frames = POSE_FRAMES.get();
        if (frames.isEmpty()) {
            POSE_FRAMES.remove();
            return;
        }

        PoseFrame frame = frames.pop();
        try {
            for (PartPoseSnapshot part : frame.parts) {
                part.applyRiderPoseToEmfPart();
            }
        } catch (RuntimeException | LinkageError exception) {
            warnPose("Could not restore FAUNA's pose to EMF's CEM humanoid parts after animation.", exception);
        } finally {
            if (frames.isEmpty()) {
                POSE_FRAMES.remove();
            }
        }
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

    private static void warnPose(String message, Throwable exception) {
        if (poseWarningLogged) {
            return;
        }
        poseWarningLogged = true;
        LOGGER.warn("[Mod Compat] {}", message, exception);
    }

    private static final class PlayerModelAccess {
        private final Method rendererMethod;
        private final Field modelField;
        private final Field[] partFields;

        private PlayerModelAccess(Method rendererMethod, Field modelField, Field[] partFields) {
            this.rendererMethod = rendererMethod;
            this.modelField = modelField;
            this.partFields = partFields;
        }
    }

    private static final class PoseFrame {
        private final List<PartPoseSnapshot> parts = new ArrayList<>();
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

        private void applyRiderPoseToEmfPart() {
            target.loadPose(pose);
            target.xScale = xScale;
            target.yScale = yScale;
            target.zScale = zScale;
            target.visible = visible;
            target.skipDraw = skipDraw;
        }
    }
}
