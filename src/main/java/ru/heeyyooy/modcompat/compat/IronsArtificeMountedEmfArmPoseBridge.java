package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;
import org.slf4j.Logger;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Keeps Iron's Artifice's pistol/rifle arm pose over Player Extension's EMF/CEM animations.
 *
 * <p>Iron's Artifice supplies its held-gun pose through NeoForge's HumanoidModel.ArmPose
 * transformer. Player Extension then evaluates its own CEM arm animations, including the
 * horse-reins pose, over those model parts. EMF Compat's PoseManager is the supported handoff
 * that restores addon-owned arm poses after the resource-pack animation pass.</p>
 *
 * <p>The capture runs at PlayerModel.setupAnim RETURN, after the held-item arm-pose transformer
 * has been applied. It is intentionally limited to the local player while mounted in Swivel's
 * third-person Orbit Camera. No direct dependency on Iron's Artifice or EMF Compat is required.</p>
 */
public final class IronsArtificeMountedEmfArmPoseBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String SOURCE = "irons_artifice";
    private static final String IRONS_ARTIFICE_MOD_ID = "irons_artifice";
    private static final String EMF_CORE_MOD_ID = "emf_compat_core";

    private static volatile boolean lookupComplete;
    private static volatile boolean failureLogged;

    private static Class<?> gunItemClass;
    private static Constructor<?> poseSnapshotConstructor;
    private static Method savePoses;
    private static Method clearPoses;
    private static Method setSourcePriority;

    private static Method setBodyState;
    private static Method clearBodyState;
    private static Object holdingGunState;
    private static Object armsPartArray;

    private static UUID activePlayerId;

    private IronsArtificeMountedEmfArmPoseBridge() {
    }

    /**
     * Called after PlayerModel.setupAnim. Snapshot the transformed gun arms so EMF Compat can
     * restore them over Player Extension's CEM pose, replacing the horse-reins arm pose.
     */
    public static void captureMountedGunPose(
            LivingEntity entity,
            PlayerModel<?> model,
            float ageInTicks
    ) {
        if (!(entity instanceof AbstractClientPlayer player)
                || player != Minecraft.getInstance().player) {
            return;
        }

        // EMF/vanilla uses ageInTicks == 0 for its first-person hand-model pass.
        // This compatibility is only for the third-person player model.
        if (ageInTicks == 0.0F
                || !ModList.get().isLoaded(IRONS_ARTIFICE_MOD_ID)
                || !ModList.get().isLoaded(EMF_CORE_MOD_ID)
                || !SwivelAimBridge.isMountedThirdPersonOrbitCameraActive(player)) {
            clearActivePose(player.getUUID());
            return;
        }

        if (!initializeApi()) {
            return;
        }

        UUID playerId = player.getUUID();
        if (activePlayerId != null && !activePlayerId.equals(playerId)) {
            clearActivePose(activePlayerId);
        }

        if (!holdsIronArtificeGun(player)) {
            clearActivePose(playerId);
            return;
        }

        try {
            Object leftArm = poseSnapshotConstructor.newInstance(model.leftArm);
            Object rightArm = poseSnapshotConstructor.newInstance(model.rightArm);
            Vector3f bodyBase = new Vector3f(model.body.x, model.body.y, model.body.z);

            // The body-follow overload preserves the gun's exact arm pose while allowing the
            // arms to follow the player's torso as the mounted model turns with Swivel.
            savePoses.invoke(
                    null,
                    playerId,
                    SOURCE,
                    leftArm,
                    rightArm,
                    null,
                    bodyBase
            );

            if (setBodyState != null && holdingGunState != null && armsPartArray != null) {
                setBodyState.invoke(null, playerId, holdingGunState, 1.0F, armsPartArray);
            }

            activePlayerId = playerId;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnFailure(exception);
        }
    }

    private static boolean holdsIronArtificeGun(AbstractClientPlayer player) {
        return gunItemClass != null
                && (gunItemClass.isInstance(player.getMainHandItem().getItem())
                || gunItemClass.isInstance(player.getOffhandItem().getItem()));
    }

    private static void clearActivePose(UUID playerId) {
        if (activePlayerId == null || !activePlayerId.equals(playerId)) {
            return;
        }

        try {
            if (clearPoses != null) {
                clearPoses.invoke(null, playerId, SOURCE);
            }
            if (clearBodyState != null && holdingGunState != null) {
                clearBodyState.invoke(null, playerId, holdingGunState);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnFailure(exception);
        } finally {
            activePlayerId = null;
        }
    }

    private static boolean initializeApi() {
        if (lookupComplete) {
            return gunItemClass != null
                    && poseSnapshotConstructor != null
                    && savePoses != null
                    && clearPoses != null;
        }

        synchronized (IronsArtificeMountedEmfArmPoseBridge.class) {
            if (lookupComplete) {
                return gunItemClass != null
                        && poseSnapshotConstructor != null
                        && savePoses != null
                        && clearPoses != null;
            }

            try {
                ClassLoader loader = IronsArtificeMountedEmfArmPoseBridge.class.getClassLoader();
                Class<?> poseSnapshotClass = Class.forName(
                        "strm.emfcompat.core.PoseSnapshot", false, loader);
                Class<?> poseManagerClass = Class.forName(
                        "strm.emfcompat.core.PoseManager", false, loader);

                gunItemClass = Class.forName(
                        "io.redspace.irons_artifice.item.GunItem", false, loader);
                poseSnapshotConstructor = poseSnapshotClass.getConstructor(
                        net.minecraft.client.model.geom.ModelPart.class);

                savePoses = poseManagerClass.getMethod(
                        "savePoses",
                        UUID.class,
                        String.class,
                        poseSnapshotClass,
                        poseSnapshotClass,
                        java.util.Map.class,
                        Vector3f.class
                );
                clearPoses = poseManagerClass.getMethod(
                        "clearPoses", UUID.class, String.class);
                setSourcePriority = poseManagerClass.getMethod(
                        "setSourcePriority", String.class, int.class);

                // Treat the held gun as a low-priority weapon stance: it overrides the seat pose,
                // while a real attack pose (priority 0) can still take control of the arms.
                setSourcePriority.invoke(null, SOURCE, -10);

                initializeBodyStateApi(loader);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                warnFailure(exception);
            } finally {
                lookupComplete = true;
            }
        }

        return gunItemClass != null
                && poseSnapshotConstructor != null
                && savePoses != null
                && clearPoses != null;
    }

    private static void initializeBodyStateApi(ClassLoader loader) {
        try {
            Class<?> bodyStatesClass = Class.forName(
                    "strm.emfcompat.core.BodyStates", false, loader);
            Class<?> bodyPartClass = Class.forName(
                    "strm.emfcompat.core.BodyStates$Part", false, loader);
            Class<?> bodyPartArrayClass = Array.newInstance(bodyPartClass, 0).getClass();

            setBodyState = bodyStatesClass.getMethod(
                    "set", UUID.class, String.class, float.class, bodyPartArrayClass);
            clearBodyState = bodyStatesClass.getMethod(
                    "clear", UUID.class, String.class);
            holdingGunState = bodyStatesClass.getField("HOLDING_GUN").get(null);

            Object arms = Array.newInstance(bodyPartClass, 1);
            @SuppressWarnings({"rawtypes", "unchecked"})
            Object armsValue = Enum.valueOf((Class<? extends Enum>) bodyPartClass, "ARMS");
            Array.set(arms, 0, armsValue);
            armsPartArray = arms;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Pose snapshots are sufficient; BodyStates is an optional signal for compatible packs.
            setBodyState = null;
            clearBodyState = null;
            holdingGunState = null;
            armsPartArray = null;
        }
    }

    private static void warnFailure(Throwable exception) {
        if (failureLogged) {
            return;
        }
        synchronized (IronsArtificeMountedEmfArmPoseBridge.class) {
            if (failureLogged) {
                return;
            }
            failureLogged = true;
            LOGGER.warn(
                    "[Mod Compat] Could not capture Iron's Artifice gun-arm poses for EMF Compat; leaving the installed arm-pose behavior unchanged.",
                    exception
            );
        }
    }
}
