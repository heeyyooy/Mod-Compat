package ru.heeyyooy.modcompat.compat.emf;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.player.Player;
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
import java.util.UUID;

/**
 * Keeps FAUNA's actual PlayerModel rider pose while EMF evaluates CEM animations.
 *
 * Do not snapshot EMFModelPartRoot.getAllVanillaPartsByNameEMF(): those are EMF's
 * internal model wrappers and can already have been reset to their vanilla pose.
 * Instead, snapshot the six parts from the live PlayerRenderer model. The EMF hook
 * runs during the render pass, after FAUNA's PlayerModel.setupAnim() injection has
 * applied the dragon rider pose.
 *
 * Player Extension X's player_face.jpm is attached below the head. Its eye, pupil,
 * eyelid and blink children are not among the six vanilla parts restored here.
 */
public final class PlayerExtensionFaunaPoseBridge {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ThreadLocal<Deque<PoseFrame>> POSE_FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static volatile boolean registrationAttempted;
    private static volatile boolean registrationWarningLogged;
    private static volatile boolean snapshotWarningLogged;
    private static volatile boolean bypassLogged;
    private static volatile boolean snapshotLogged;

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
                LOGGER.info("[Mod Compat] Registered Player Extension X / FAUNA live PlayerModel pose hook.");
            } else {
                warnRegistration("EMF rejected the Player Extension X / FAUNA animation hook.", null);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnRegistration("Could not register the Player Extension X / FAUNA animation hook.", exception);
        }
    }

    /**
     * Returns true only for FAUNA's pause predicate and the local player on a Book
     * of Dragons dragon. All other EMF pause conditions remain authoritative.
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
            LOGGER.info("[Mod Compat] Ignoring only FAUNA's EMF pause predicate for the local Book of Dragons rider.");
        }
        return true;
    }

    private static boolean isFaunaPauseCondition(Object pauseCondition) {
        if (pauseCondition == null) {
            return false;
        }

        try {
            if ("net.magister.liberanimalium.interop.ForeignModels"
                    .equals(pauseCondition.getClass().getNestHost().getName())) {
                return true;
            }
        } catch (LinkageError | RuntimeException ignored) {
            // Fall back to the generated lambda class name.
        }

        return pauseCondition.getClass().getName()
                .startsWith("net.magister.liberanimalium.interop.ForeignModels$$Lambda");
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
                    restoreLivePlayerPose();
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

            Object emfEntity = invokeNoArgs(state, "emfEntity");
            Object stateUuid = invokeNoArgs(state, "uuid");
            if (!(emfEntity instanceof Player renderedPlayer)
                    || !(stateUuid instanceof UUID entityId)
                    || !entityId.equals(minecraft.player.getUUID())
                    || !renderedPlayer.getUUID().equals(minecraft.player.getUUID())
                    || Boolean.TRUE.equals(invokeNoArgs(state, "isFirstPersonHand"))) {
                return;
            }

            ModelPart[] liveParts = getLivePlayerModelParts(minecraft);
            if (liveParts == null || liveParts.length != 6) {
                return;
            }

            for (ModelPart part : liveParts) {
                if (part == null) {
                    frame.parts.clear();
                    return;
                }
                frame.parts.add(new PartPoseSnapshot(part));
            }

            if (!snapshotLogged) {
                snapshotLogged = true;
                LOGGER.info("[Mod Compat] Capturing FAUNA's live PlayerRenderer pose for all six humanoid parts before EMF CEM animation.");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            frame.parts.clear();
            warnSnapshot(exception);
        }
    }

    private static ModelPart[] getLivePlayerModelParts(Minecraft minecraft)
            throws ReflectiveOperationException {
        PlayerModelAccess access = getPlayerModelAccess(minecraft.player.getClass().getClassLoader());
        Object renderer = access.rendererMethod.invoke(minecraft.getEntityRenderDispatcher(), minecraft.player);
        if (renderer == null) {
            return null;
        }

        Object model = access.modelField.get(renderer);
        if (model == null) {
            return null;
        }

        return new ModelPart[]{
                (ModelPart) access.partFields[0].get(model), // head
                (ModelPart) access.partFields[1].get(model), // body
                (ModelPart) access.partFields[2].get(model), // rightArm
                (ModelPart) access.partFields[3].get(model), // leftArm
                (ModelPart) access.partFields[4].get(model), // rightLeg
                (ModelPart) access.partFields[5].get(model)  // leftLeg
        };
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
            Method rendererMethod = dispatcherClass.getMethod("getRenderer", net.minecraft.world.entity.Entity.class);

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

    private static void restoreLivePlayerPose() {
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
        LOGGER.warn("[Mod Compat] Could not capture or restore FAUNA's live PlayerRenderer pose around the CEM animation pass.", exception);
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
        private final ModelPart part;
        private final PartPose pose;
        private final float xScale;
        private final float yScale;
        private final float zScale;
        private final boolean visible;
        private final boolean skipDraw;

        private PartPoseSnapshot(ModelPart part) {
            this.part = part;
            this.pose = part.storePose();
            this.xScale = part.xScale;
            this.yScale = part.yScale;
            this.zScale = part.zScale;
            this.visible = part.visible;
            this.skipDraw = part.skipDraw;
        }

        private void restore() {
            part.loadPose(pose);
            part.xScale = xScale;
            part.yScale = yScale;
            part.zScale = zScale;
            part.visible = visible;
            part.skipDraw = skipDraw;
        }
    }
}
