package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import ru.heeyyooy.modcompat.mixin.SwivelServerboundMovementPacketAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.Locale;
import org.slf4j.Logger;

/** Calls Swivel's public aim helpers without requiring Swivel at compile time. */
public final class SwivelAimBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ThreadLocal<Boolean> AIM_STARTED = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> PICKUP_ACTION = new ThreadLocal<>();
    private static final ThreadLocal<SpellTargetScope> SPELL_TARGET_SCOPE = new ThreadLocal<>();

    private static volatile boolean lookupComplete;
    private static Method activeMethod;
    private static Method beginAimMethod;
    private static Method endAimMethod;

    // Keep the last Orbit Camera direction briefly so delayed server particle packets still
    // use the aim that was active when the spell/attack was released.
    private static volatile Entity cachedParticleSource;
    private static volatile float cachedParticleYaw;
    private static volatile float cachedParticlePitch;
    private static volatile int cachedParticleAimExpiryTick = -1;

    // Combat aiming is a separate mounted state: the horse keeps its own heading,
    // while the rider can use the Orbit Camera direction without being clamped by the mount.
    // Once the action and its short release animation finish, vanilla passenger rotation resumes.
    private static final int MOUNTED_ACTION_RELEASE_GRACE_TICKS = 6;
    private static final int MOUNTED_MELEE_RELEASE_GRACE_TICKS = 8;
    private static volatile MountedCombatState mountedCombatState;
    private static boolean mountedHorseHeadingLocked;
    private static volatile Entity mountedSteeringVehicle;
    private static volatile float mountedSteeringYaw;
    private static volatile float mountedSteeringPitch;
    private static volatile boolean mountedSteeringCaptured;
    private static int lastSteeringSnapshotTick = Integer.MIN_VALUE;
    private static int lastHorseYawWriteLogTick = Integer.MIN_VALUE;
    private static int lastMovementPacketLogTick = Integer.MIN_VALUE;


    private record MountedCombatState(
            Entity vehicle,
            float vehicleYaw,
            float vehiclePitch,
            float aimYaw,
            float aimPitch,
            int expiryTick
    ) {
    }

    private SwivelAimBridge() {
    }



    /**
     * Replaces the mounted Orbit crosshair target with a ray cast from the actual rendered
     * camera. Vanilla 1.21.1 still calculates the target along the rider's entity look vector,
     * which differs from Swivel's independently rotated Orbit camera.
     *
     * The camera ray is extended by the camera-to-eye offset, but entity/block reach is still
     * validated from the rider so the client cannot select targets the server will reject.
     */
    public static void updateMountedOrbitCrosshair(float partialTicks) {
        Minecraft minecraft = Minecraft.getInstance();
        Player rider = minecraft.player;
        if (rider == null || minecraft.level == null
                || !isMountedOnHorse(rider)
                || !isOrbitThirdPersonActive(rider)) {
            return;
        }

        var camera = minecraft.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.getEntity() != rider) {
            return;
        }

        Vec3 cameraPosition = camera.getPosition();
        var cameraLook = camera.getLookVector();
        Vec3 direction = new Vec3(cameraLook.x, cameraLook.y, cameraLook.z).normalize();
        if (direction.lengthSqr() < 1.0E-8D) {
            return;
        }

        double blockReach = rider.blockInteractionRange();
        double entityReach = rider.entityInteractionRange();
        Vec3 playerEye = rider.getEyePosition(partialTicks);
        double cameraOffset = cameraPosition.distanceTo(playerEye);

        // Orbit's camera sits behind the rider. Extend the ray by that offset, then apply
        // the normal interaction-range check from the rider to each candidate.
        double maxCameraReach = Math.max(blockReach, entityReach) + cameraOffset;
        Vec3 rayEnd = cameraPosition.add(direction.scale(maxCameraReach));

        BlockHitResult blockHit = minecraft.level.clip(new ClipContext(
                cameraPosition,
                rayEnd,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                rider
        ));
        boolean hasBlockHit = blockHit.getType() != HitResult.Type.MISS;
        double blockDistanceSqr = hasBlockHit
                ? cameraPosition.distanceToSqr(blockHit.getLocation())
                : Double.MAX_VALUE;

        double entityCameraReach = entityReach + cameraOffset;
        Vec3 entityRayEnd = cameraPosition.add(direction.scale(entityCameraReach));
        AABB searchBounds = new AABB(cameraPosition, entityRayEnd).inflate(1.0D);

        Entity nearestEntity = null;
        Vec3 nearestEntityHit = null;
        double nearestEntityDistanceSqr = Double.MAX_VALUE;

        for (Entity candidate : minecraft.level.getEntities(
                rider,
                searchBounds,
                entity -> entity != rider.getVehicle()
                        && entity.isPickable()
                        && !entity.isSpectator()
                        && rider.canInteractWithEntity(entity, entityReach))) {
            AABB targetBounds = candidate.getBoundingBox().inflate(0.3D);
            var intersection = targetBounds.clip(cameraPosition, entityRayEnd);
            if (intersection.isEmpty() && !targetBounds.contains(cameraPosition)) {
                continue;
            }

            Vec3 hitPosition = intersection.orElse(cameraPosition);
            double distanceSqr = cameraPosition.distanceToSqr(hitPosition);
            if (distanceSqr < nearestEntityDistanceSqr) {
                nearestEntity = candidate;
                nearestEntityHit = hitPosition;
                nearestEntityDistanceSqr = distanceSqr;
            }
        }

        HitResult orbitHit;
        if (nearestEntity != null
                && nearestEntityHit != null
                && nearestEntityDistanceSqr < blockDistanceSqr) {
            orbitHit = new EntityHitResult(nearestEntity, nearestEntityHit);
        } else if (hasBlockHit) {
            if (rider.canInteractWithBlock(blockHit.getBlockPos(), blockReach)) {
                orbitHit = blockHit;
            } else {
                orbitHit = BlockHitResult.miss(
                        blockHit.getLocation(),
                        blockHit.getDirection(),
                        blockHit.getBlockPos()
                );
            }
        } else {
            orbitHit = BlockHitResult.miss(
                    rayEnd,
                    Direction.getNearest(direction.x, direction.y, direction.z),
                    BlockPos.containing(rayEnd)
            );
        }

        minecraft.hitResult = orbitHit;
        minecraft.crosshairPickEntity = orbitHit instanceof EntityHitResult entityHit
                ? entityHit.getEntity()
                : null;
    }

    /**
     * Logs the exact crosshair result consumed by Minecraft when the player starts an attack.
     * This is intentionally limited to mounted combat to avoid filling normal gameplay logs.
     */
    public static void logAttackInput(String stage, HitResult hitResult, Entity crosshairEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (!isMountedOnHorse(player)) {
            return;
        }

        var camera = minecraft.gameRenderer.getMainCamera();
        boolean cameraReady = camera.isInitialized();
        Vec3 cameraPosition = cameraReady ? camera.getPosition() : player.getEyePosition();
        Vec3 cameraLook = Vec3.ZERO;
        if (cameraReady) {
            var look = camera.getLookVector();
            cameraLook = new Vec3(look.x, look.y, look.z);
        }

        AimRotation orbitAim = readOrbitAim(player);
        boolean orbitActive = isOrbitThirdPersonActive(player);
        Entity hitEntity = hitResult instanceof EntityHitResult entityHit
                ? entityHit.getEntity() : null;

        LOGGER.info(
                "[Mod Compat][Orbit Attack] stage={} tick={} playerRot=({}, {}) mount={} mountRot=({}, {}) "
                        + "firstPerson={} swivelLoaded={} orbitThirdPersonActive={} cameraReady={} "
                        + "cameraEntityMatchesPlayer={} cameraPos={} cameraLook={} orbitAim={} "
                        + "keys={} mountMotion={} combatState={} crosshairPick={} hitResultType={} "
                        + "hitLocation={} hitEntity={} rayToHitEntity={}",
                stage,
                player.tickCount,
                player.getYRot(),
                player.getXRot(),
                describeEntity(player.getVehicle()),
                player.getVehicle().getYRot(),
                player.getVehicle().getXRot(),
                minecraft.options.getCameraType().isFirstPerson(),
                ModList.get().isLoaded("swivel"),
                orbitActive,
                cameraReady,
                cameraReady && camera.getEntity() == player,
                cameraPosition,
                cameraLook,
                describeAim(orbitAim),
                describeControls(minecraft),
                describeMotion(player.getVehicle()),
                describeCombatState(player.getVehicle()),
                describeEntity(crosshairEntity),
                hitResult == null ? "null" : hitResult.getType(),
                hitResult == null ? "null" : hitResult.getLocation(),
                describeEntity(hitEntity),
                describeRayAlignment(hitEntity, cameraPosition, cameraLook)
        );
    }

    /** Logs whether Minecraft considered the click handled after startAttack returned. */
    public static void logAttackInputResult(boolean result) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (!isMountedOnHorse(player)) {
            return;
        }
        LOGGER.info(
                "[Mod Compat][Orbit Attack] stage=START_ATTACK_RETURN tick={} handled={} hitResult={} crosshairPick={}",
                player.tickCount,
                result,
                minecraft.hitResult == null ? "null" : minecraft.hitResult.getType(),
                describeEntity(minecraft.crosshairPickEntity)
        );
    }

    /** Logs the target selected by MultiPlayerGameMode and each Player.attack phase. */
    public static void logAttackTarget(String stage, Entity player, Entity target) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player == null || player != minecraft.player || !isMountedOnHorse(player)) {
            return;
        }

        AimRotation orbitAim = readOrbitAim(player);
        var camera = minecraft.gameRenderer.getMainCamera();
        Vec3 cameraPosition = camera.isInitialized() ? camera.getPosition() : player.getEyePosition();
        Vec3 cameraLook = Vec3.ZERO;
        if (camera.isInitialized()) {
            var look = camera.getLookVector();
            cameraLook = new Vec3(look.x, look.y, look.z);
        }

        LOGGER.info(
                "[Mod Compat][Orbit Attack] stage={} tick={} target={} targetDistance={} "
                        + "targetDirectionFromRider={} playerRot=({}, {}) mountRot=({}, {}) "
                        + "orbitThirdPersonActive={} orbitAim={} keys={} mountMotion={} "
                        + "combatState={} rayToTarget={}",
                stage,
                player.tickCount,
                describeEntity(target),
                target == null ? "n/a" : String.format(Locale.ROOT, "%.3f", player.distanceTo(target)),
                describeDirectionToTarget(player, target),
                player.getYRot(),
                player.getXRot(),
                player.getVehicle().getYRot(),
                player.getVehicle().getXRot(),
                isOrbitThirdPersonActive(player),
                describeAim(orbitAim),
                describeControls(minecraft),
                describeMotion(player.getVehicle()),
                describeCombatState(player.getVehicle()),
                describeRayAlignment(target, cameraPosition, cameraLook)
        );
    }

    /** Logs the exact entity ID in the interaction packet queued for the server. */
    public static void logInteractPacket(String stage, int targetEntityId) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (!isMountedOnHorse(player)) {
            return;
        }

        Entity packetTarget = minecraft.level == null ? null : minecraft.level.getEntity(targetEntityId);
        MountedCombatState state = mountedCombatState;
        MountedActionPacketRotation packetRotation = MOUNTED_ACTION_PACKET_ROTATION.get();

        LOGGER.info(
                "[Mod Compat][Orbit Attack] stage=INTERACT_PACKET_{} tick={} targetId={} target={} "
                        + "playerRot=({}, {}) mountRot=({}, {}) orbitThirdPersonActive={} keys={} "
                        + "mountMotion={} combatState={} packetRotation={}",
                stage,
                player.tickCount,
                targetEntityId,
                describeEntity(packetTarget),
                player.getYRot(),
                player.getXRot(),
                player.getVehicle().getYRot(),
                player.getVehicle().getXRot(),
                isOrbitThirdPersonActive(player),
                describeControls(minecraft),
                describeMotion(player.getVehicle()),
                state == null ? "null" : String.format(
                        Locale.ROOT, "aim=(%.2f,%.2f),mount=(%.2f,%.2f),expires=%d",
                        state.aimYaw(), state.aimPitch(),
                        state.vehicleYaw(), state.vehiclePitch(), state.expiryTick()),
                packetRotation == null ? "null" : String.format(
                        Locale.ROOT, "aim=(%.2f,%.2f),mount=(%.2f,%.2f)",
                        packetRotation.aimYaw(), packetRotation.aimPitch(),
                        packetRotation.vehicleYaw(), packetRotation.vehiclePitch())
        );
    }

    private static boolean isMountedSteeringInputActive(Minecraft minecraft) {
        return minecraft.options.keyUp.isDown()
                || minecraft.options.keyLeft.isDown()
                || minecraft.options.keyDown.isDown()
                || minecraft.options.keyRight.isDown();
    }

    private static String describeControls(Minecraft minecraft) {
        var options = minecraft.options;
        return String.format(
                Locale.ROOT,
                "W=%s A=%s S=%s D=%s ATTACK=%s USE=%s JUMP=%s SPRINT=%s",
                options.keyUp.isDown(),
                options.keyLeft.isDown(),
                options.keyDown.isDown(),
                options.keyRight.isDown(),
                options.keyAttack.isDown(),
                options.keyUse.isDown(),
                options.keyJump.isDown(),
                options.keySprint.isDown()
        );
    }

    /** Heading and velocity are logged separately: the horse can face one way while sliding another. */
    private static String describeMotion(Entity entity) {
        if (entity == null) {
            return "null";
        }
        Vec3 velocity = entity.getDeltaMovement();
        double horizontalSpeed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        String velocityYaw = horizontalSpeed < 1.0E-4
                ? "stationary"
                : String.format(Locale.ROOT, "%.2f",
                Math.toDegrees(Math.atan2(-velocity.x, velocity.z)));
        return String.format(
                Locale.ROOT,
                "pos=%s velocity=(%.4f,%.4f,%.4f) horizontalSpeed=%.4f velocityYaw=%s entityYaw=%.2f",
                entity.position(),
                velocity.x, velocity.y, velocity.z,
                horizontalSpeed, velocityYaw, entity.getYRot()
        );
    }

    private static String describeCombatState(Entity vehicle) {
        MountedCombatState state = mountedCombatState;
        if (state == null) {
            return "none";
        }
        if (vehicle != null && state.vehicle() != vehicle) {
            return "differentVehicle(savedId=" + state.vehicle().getId() + ")";
        }
        return String.format(
                Locale.ROOT,
                "savedMountYaw=%.2f savedMountPitch=%.2f aimYaw=%.2f aimPitch=%.2f expiryTick=%d",
                state.vehicleYaw(), state.vehiclePitch(), state.aimYaw(), state.aimPitch(),
                state.expiryTick()
        );
    }

    private static String describeDirectionToTarget(Entity attacker, Entity target) {
        if (attacker == null || target == null) {
            return "n/a";
        }
        Vec3 delta = target.getBoundingBox().getCenter().subtract(attacker.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        return String.format(Locale.ROOT, "yaw=%.2f,pitch=%.2f,delta=%s", yaw, pitch, delta);
    }

    private static String describeRotationCallers() {
        StackTraceElement[] frames = Thread.currentThread().getStackTrace();
        StringBuilder callers = new StringBuilder();
        int appended = 0;
        for (int i = 2; i < frames.length && appended < 6; i++) {
            StackTraceElement frame = frames[i];
            String className = frame.getClassName();
            if (className.contains("SwivelAimBridge") || className.contains("Thread")) {
                continue;
            }
            if (callers.length() > 0) {
                callers.append(" <- ");
            }
            int packageSeparator = className.lastIndexOf('.');
            callers.append(packageSeparator >= 0 ? className.substring(packageSeparator + 1) : className)
                    .append('.').append(frame.getMethodName());
            appended++;
        }
        return callers.toString();
    }

    private static void logMountedSteeringSnapshot(String stage, Entity rider) {
        if (rider == null || rider != Minecraft.getInstance().player
                || !isMountedOnHorse(rider)) {
            return;
        }
        int tick = rider.tickCount;
        if (lastSteeringSnapshotTick != Integer.MIN_VALUE
                && tick >= lastSteeringSnapshotTick
                && tick - lastSteeringSnapshotTick < 4) {
            return;
        }
        lastSteeringSnapshotTick = tick;

        Minecraft minecraft = Minecraft.getInstance();
        Entity horse = rider.getVehicle();
        AimRotation aim = readMountedOrbitAim(rider);
        var camera = minecraft.gameRenderer.getMainCamera();
        Vec3 cameraLook = Vec3.ZERO;
        if (camera.isInitialized() && camera.getEntity() == rider) {
            var look = camera.getLookVector();
            cameraLook = new Vec3(look.x, look.y, look.z);
        }
        LOGGER.info(
                "[Mod Compat][Horse Steering] stage={} tick={} keys={} steeringKeyDown={} "
                        + "horse={} horseYaw=({},{}) horseMotion={} riderYaw=({},{}) riderMotion={} "
                        + "orbitAim={} cameraLook={} combatActive={} combatState={}",
                stage,
                tick,
                describeControls(minecraft),
                isMountedSteeringInputActive(minecraft),
                describeEntity(horse),
                horse.getYRot(), horse.getXRot(),
                describeMotion(horse),
                rider.getYRot(), rider.getXRot(),
                describeMotion(rider),
                describeAim(aim),
                cameraLook,
                mountedCombatState != null && mountedCombatState.vehicle() == horse
                        && tick <= mountedCombatState.expiryTick(),
                describeCombatState(horse)
        );
    }

    private static String describeEntity(Entity entity) {
        if (entity == null) {
            return "null";
        }
        return String.format(
                Locale.ROOT,
                "%s{id=%d,type=%s,pos=%s,bounds=%s}",
                entity.getName().getString(),
                entity.getId(),
                entity.getType(),
                entity.position(),
                entity.getBoundingBox()
        );
    }

    private static String describeAim(AimRotation aim) {
        return aim == null ? "null" : String.format(Locale.ROOT, "(yaw=%.2f,pitch=%.2f)", aim.yaw(), aim.pitch());
    }

    private static String describeRayAlignment(Entity target, Vec3 origin, Vec3 direction) {
        if (target == null || direction.lengthSqr() < 1.0E-8) {
            return "n/a";
        }
        Vec3 toCenter = target.getBoundingBox().getCenter().subtract(origin);
        double length = toCenter.length();
        if (length < 1.0E-6) {
            return "0deg";
        }
        double dot = Math.max(-1.0, Math.min(1.0, toCenter.normalize().dot(direction.normalize())));
        double angle = Math.toDegrees(Math.acos(dot));
        return String.format(Locale.ROOT, "%.2fdeg(dot=%.4f,centerDistance=%.3f)", angle, dot, length);
    }


    private static final class SpellTargetScope {
        private final Entity entity;
        private final float originalYaw;
        private final float originalPitch;
        private final float originalYawO;
        private final float originalPitchO;
        private final float aimYaw;
        private final float aimPitch;
        private int depth = 1;

        private SpellTargetScope(
                Entity entity,
                float originalYaw,
                float originalPitch,
                float originalYawO,
                float originalPitchO,
                float aimYaw,
                float aimPitch
        ) {
            this.entity = entity;
            this.originalYaw = originalYaw;
            this.originalPitch = originalPitch;
            this.originalYawO = originalYawO;
            this.originalPitchO = originalPitchO;
            this.aimYaw = aimYaw;
            this.aimPitch = aimPitch;
        }
    }

    private record AimRotation(float yaw, float pitch) {
    }

    private record MountedAttackExecution(
            Entity player,
            float originalYaw,
            float originalPitch,
            float originalYawO,
            float originalPitchO
    ) {
    }

    private record MountedActionPacketRotation(
            Entity vehicle,
            float vehicleYaw,
            float vehiclePitch,
            float aimYaw,
            float aimPitch
    ) {
    }

    private static final ThreadLocal<MountedAttackExecution> MOUNTED_ATTACK_EXECUTION =
            new ThreadLocal<>();
    private static final ThreadLocal<MountedActionPacketRotation> MOUNTED_ACTION_PACKET_ROTATION =
            new ThreadLocal<>();
    private static final ThreadLocal<Boolean> SENDING_MOUNTED_ACTION_ROTATION =
            new ThreadLocal<>();

    public static void beginPickupAction() {
        PICKUP_ACTION.set(Boolean.TRUE);
    }

    public static void endPickupAction() {
        PICKUP_ACTION.remove();
    }

    /** True only while Interactic's local raycast is executing in a Swivel aim scope. */
    public static boolean isPickupOrbitRayActive(Entity cameraEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        return Boolean.TRUE.equals(AIM_STARTED.get())
                && cameraEntity != null
                && cameraEntity == minecraft.player;
    }

    /** Actual rendered camera origin used by the crosshair in Swivel Orbit Camera. */
    public static Vec3 pickupRayStart(Entity cameraEntity, float partialTicks) {
        if (!isPickupOrbitRayActive(cameraEntity)) {
            return cameraEntity.getEyePosition(partialTicks);
        }

        Minecraft minecraft = Minecraft.getInstance();
        var camera = minecraft.gameRenderer.getMainCamera();
        if (camera.isInitialized() && camera.getEntity() == cameraEntity) {
            return camera.getPosition();
        }
        return cameraEntity.getEyePosition(partialTicks);
    }

    /** Actual rendered camera direction used by the crosshair in Swivel Orbit Camera. */
    public static Vec3 pickupRayDirection(Entity cameraEntity, float partialTicks) {
        if (!isPickupOrbitRayActive(cameraEntity)) {
            return cameraEntity.getViewVector(partialTicks);
        }

        Minecraft minecraft = Minecraft.getInstance();
        var camera = minecraft.gameRenderer.getMainCamera();
        if (camera.isInitialized() && camera.getEntity() == cameraEntity) {
            var look = camera.getLookVector();
            return new Vec3(look.x(), look.y(), look.z());
        }
        return cameraEntity.getViewVector(partialTicks);
    }

    /** Starts a new Interactic raycast using Swivel's Orbit Camera aim. */
    public static void begin(Entity cameraEntity) {
        AIM_STARTED.remove();

        Minecraft minecraft = Minecraft.getInstance();
        if (cameraEntity == null || cameraEntity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        if (startSwivelAim()) {
            AIM_STARTED.set(Boolean.TRUE);
        }
    }

    /**
     * Spell Engine reads the caster's entity yaw/pitch while finding targets. Temporarily expose
     * Orbit Camera angles only for that synchronous calculation, then restore the steering yaw.
     * Nested findTargets overloads share one scope so original rotations are restored once.
     */
    public static void beginSpellTargeting(Entity caster) {
        Minecraft minecraft = Minecraft.getInstance();
        if (caster == null || caster != minecraft.player
                || !ModList.get().isLoaded("swivel")
                || !ModList.get().isLoaded("spell_engine")) {
            return;
        }

        SpellTargetScope current = SPELL_TARGET_SCOPE.get();
        if (current != null && current.entity == caster) {
            current.depth++;
            return;
        }

        AimRotation aim = isMountedOnHorse(caster)
                ? readMountedOrbitAim(caster)
                : readOrbitAim(caster);
        if (aim == null) {
            return;
        }

        beginMountedCombatAction(caster);
        SpellTargetScope scope = new SpellTargetScope(
                caster,
                caster.getYRot(),
                caster.getXRot(),
                caster.yRotO,
                caster.xRotO,
                aim.yaw(),
                aim.pitch()
        );
        SPELL_TARGET_SCOPE.set(scope);

        // SpellTarget uses caster.getViewVector()/getYRot for its target ray.
        // This is synchronous and is restored in endSpellTargeting before the next entity tick.
        caster.setYRot(aim.yaw());
        caster.setXRot(aim.pitch());
        caster.yRotO = aim.yaw();
        caster.xRotO = aim.pitch();
    }

    public static void endSpellTargeting(Entity caster) {
        SpellTargetScope scope = SPELL_TARGET_SCOPE.get();
        if (scope == null || scope.entity != caster) {
            return;
        }

        if (--scope.depth > 0) {
            return;
        }

        SPELL_TARGET_SCOPE.remove();

        Minecraft minecraft = Minecraft.getInstance();
        if (caster != minecraft.player) {
            return;
        }

        // Restore movement/horse steering rotation immediately after target calculation.
        caster.setYRot(scope.originalYaw);
        caster.setXRot(scope.originalPitch);
        caster.yRotO = scope.originalYawO;
        caster.xRotO = scope.originalPitchO;

        rememberParticleAim(caster, scope.aimYaw, scope.aimPitch);
        AimRotation aim = new AimRotation(scope.aimYaw, scope.aimPitch);
        if (isMountedOnHorse(caster)) {
            extendMountedCombatState(caster, MOUNTED_MELEE_RELEASE_GRACE_TICKS, aim);
        } else {
            applyRotation(caster, scope.aimYaw, scope.aimPitch);
            sendRotationPacket(minecraft, caster, scope.aimYaw, scope.aimPitch);
        }
    }

    /** Aligns the player's server-visible facing with the current Orbit Camera direction. */
    public static void alignPlayerToOrbitAim(Entity cameraEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (cameraEntity == null || cameraEntity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        boolean mounted = isMountedOnHorse(cameraEntity);
        AimRotation aim = mounted ? readMountedOrbitAim(cameraEntity) : readOrbitAim(cameraEntity);
        if (aim == null) {
            return;
        }

        if (mounted) {
            extendMountedCombatState(cameraEntity, MOUNTED_MELEE_RELEASE_GRACE_TICKS, aim);
            return;
        }

        applyRotation(cameraEntity, aim.yaw(), aim.pitch());
        sendRotationPacket(minecraft, cameraEntity, aim.yaw(), aim.pitch());
    }

    /**
     * Temporarily exposes the Orbit yaw to the local Player.attack calculation only.
     * The yaw is restored before the next vehicle tick; the visible body/head keep the aim pose.
     */
    public static void beginMountedAttackExecution(Entity rider) {
        Minecraft minecraft = Minecraft.getInstance();
        if (rider == null || rider != minecraft.player || !isMountedOnHorse(rider)
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        AimRotation aim = readMountedOrbitAim(rider);
        if (aim == null) {
            return;
        }

        updateMountedSteeringRotation(rider, true);
        extendMountedCombatState(rider, MOUNTED_MELEE_RELEASE_GRACE_TICKS, aim);
        if (MOUNTED_ATTACK_EXECUTION.get() != null) {
            return;
        }

        float steeringYaw = getMountedSteeringYaw(rider);
        MOUNTED_ATTACK_EXECUTION.set(new MountedAttackExecution(
                rider, steeringYaw, rider.getXRot(), steeringYaw, rider.xRotO));
        // Expose Orbit aim only during the synchronous attack calculation. Restore the horse's
        // live steering heading immediately afterwards so the next vehicle tick can turn normally.
        rider.setYRot(aim.yaw());
        rider.yRotO = aim.yaw();
    }

    /** Restores the steering yaw immediately after the local attack has been evaluated. */
    public static void endMountedAttackExecution(Entity rider) {
        MountedAttackExecution execution = MOUNTED_ATTACK_EXECUTION.get();
        if (execution == null || execution.player() != rider) {
            return;
        }
        MOUNTED_ATTACK_EXECUTION.remove();

        if (rider == null || rider != Minecraft.getInstance().player
                || !isMountedOnHorse(rider)) {
            return;
        }

        float steeringYaw = getMountedSteeringYaw(rider);
        rider.setYRot(steeringYaw);
        rider.setXRot(execution.originalPitch());
        rider.yRotO = steeringYaw;
        rider.xRotO = execution.originalPitchO();
        if (rider instanceof LivingEntity living) {
            living.setYBodyRot(steeringYaw);
        }
        LOGGER.info(
                "[Mod Compat][Horse Steering] stage=ATTACK_STEERING_RESTORED tick={} "
                        + "restoredYaw={} horseYaw={} attackAimWasTemporarilyApplied=true",
                rider.tickCount,
                steeringYaw,
                rider.getVehicle().getYRot()
        );
    }

    /** Aligns the rider for a melee/skill action without sending combat yaw to the mount. */
    public static void alignPlayerToMountedCombatAim(Entity cameraEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (cameraEntity == null || cameraEntity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        boolean mounted = isMountedOnHorse(cameraEntity);
        AimRotation aim = mounted ? readMountedOrbitAim(cameraEntity) : readOrbitAim(cameraEntity);
        if (aim == null) {
            return;
        }

        if (mounted) {
            extendMountedCombatState(cameraEntity, MOUNTED_MELEE_RELEASE_GRACE_TICKS, aim);
        } else {
            applyRotation(cameraEntity, aim.yaw(), aim.pitch());
            sendRotationPacket(minecraft, cameraEntity, aim.yaw(), aim.pitch());
        }
    }

    /**
     * Captures the mount heading before Swivel applies its camera-facing vehicle rotation.
     * This runs at client-tick PRE, before the controlled horse is ticked.
     */
    public static void captureMountedCombatInput() {
        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (player == null || minecraft.screen != null
                || !ModList.get().isLoaded("swivel")
                || !isMountedOnHorse(player)) {
            return;
        }

        boolean actionInputActive = isMountedCombatInputActive(minecraft);
        boolean combatStateActive = isMountedCombatActive(player);
        boolean steeringInputActive = isMountedSteeringInputActive(minecraft);

        // Capture the current independent heading before the attack state sends its server
        // snapshot. On the first combat tick, initialize from the horse rather than aim.
        updateMountedSteeringRotation(player, actionInputActive || combatStateActive);
        if (actionInputActive) {
            beginMountedCombatAction(player);
            combatStateActive = isMountedCombatActive(player);
        } else if (combatStateActive && steeringInputActive) {
            refreshMountedCombatHeading(player);
        }

        if (actionInputActive || (combatStateActive && steeringInputActive)) {
            logMountedSteeringSnapshot("CLIENT_TICK_PRE_BEFORE_HORSE_CONTROL", player);
        }
    }

    /**
     * Refreshes the server's independent horse heading while steering continues during the
     * short post-attack grace window. This does not extend the local attack window.
     */
    private static void refreshMountedCombatHeading(Entity rider) {
        if (!(rider instanceof Player player) || !isMountedOnHorse(rider)) {
            return;
        }

        MountedCombatState current = mountedCombatState;
        if (current == null || current.vehicle() != rider.getVehicle()
                || rider.tickCount > current.expiryTick()) {
            return;
        }

        AimRotation aim = readMountedOrbitAim(rider);
        if (aim == null) {
            return;
        }

        float steeringYaw = getMountedSteeringYaw(rider);
        float steeringPitch = getMountedSteeringPitch(rider);
        MountedHorseCombatState.begin(
                player,
                MOUNTED_ACTION_RELEASE_GRACE_TICKS,
                aim.yaw(),
                aim.pitch(),
                steeringYaw,
                steeringPitch
        );
        MountedCombatStatePayload.sendIfSupported(
                aim.yaw(), aim.pitch(), steeringYaw, steeringPitch
        );
    }

    /**
     * Remembers the rider yaw that represents movement steering, not the temporary Orbit aim.
     * Swivel deliberately turns the rider toward the crosshair when attacking, so that yaw must
     * not become the horse's steering target.
     */
    private static void updateMountedSteeringRotation(Entity rider, boolean combatWindowActive) {
        if (rider == null || !isMountedOnHorse(rider)) {
            resetMountedSteeringRotation();
            return;
        }

        Entity vehicle = rider.getVehicle();
        AimRotation aim = readMountedOrbitAim(rider);
        if (!mountedSteeringCaptured || mountedSteeringVehicle != vehicle) {
            mountedSteeringVehicle = vehicle;
            mountedSteeringYaw = vehicle.getYRot();
            mountedSteeringPitch = vehicle.getXRot();
            mountedSteeringCaptured = true;
        }

        float riderYaw = rider.getYRot();
        float riderPitch = rider.getXRot();
        boolean riderYawIsAim = aim != null
                && Math.abs(net.minecraft.util.Mth.wrapDegrees(riderYaw - aim.yaw())) < 1.0F;
        boolean riderPitchIsAim = aim != null
                && Math.abs(riderPitch - aim.pitch()) < 1.0F;

        // Outside combat, the rider yaw is the normal Swivel movement heading. During combat,
        // update it only when it is not the attack aim (for example, a normal steering change).
        if (!combatWindowActive || !riderYawIsAim) {
            mountedSteeringYaw = riderYaw;
        }
        if (!combatWindowActive || !riderPitchIsAim) {
            mountedSteeringPitch = riderPitch;
        }
    }

    private static float getMountedSteeringYaw(Entity rider) {
        if (rider == null || !isMountedOnHorse(rider)) {
            return rider == null ? 0.0F : rider.getYRot();
        }
        if (!mountedSteeringCaptured || mountedSteeringVehicle != rider.getVehicle()) {
            mountedSteeringVehicle = rider.getVehicle();
            mountedSteeringYaw = rider.getVehicle().getYRot();
            mountedSteeringPitch = rider.getVehicle().getXRot();
            mountedSteeringCaptured = true;
        }
        return mountedSteeringYaw;
    }

    private static float getMountedSteeringPitch(Entity rider) {
        if (rider == null || !isMountedOnHorse(rider)) {
            return rider == null ? 0.0F : rider.getXRot();
        }
        getMountedSteeringYaw(rider);
        return mountedSteeringPitch;
    }

    private static void resetMountedSteeringRotation() {
        mountedSteeringVehicle = null;
        mountedSteeringCaptured = false;
        mountedSteeringYaw = 0.0F;
        mountedSteeringPitch = 0.0F;
    }

    /**
     * Restores the entity yaw used by vanilla horse control after Swivel temporarily points the
     * rider at the attack target. Head yaw may continue to track the Orbit camera independently.
     */
    private static void restoreMountedSteeringPose(Entity rider, String stage, boolean sendPacket) {
        if (rider == null || rider != Minecraft.getInstance().player || !isMountedOnHorse(rider)) {
            return;
        }

        float steeringYaw = getMountedSteeringYaw(rider);
        float steeringPitch = getMountedSteeringPitch(rider);
        AimRotation aim = readMountedOrbitAim(rider);
        rider.setYRot(steeringYaw);
        rider.yRotO = steeringYaw;
        if (rider instanceof LivingEntity living) {
            living.setYBodyRot(steeringYaw);
            if (aim != null) {
                living.setYHeadRot(aim.yaw());
            }
        }

        if (sendPacket) {
            sendRotationPacket(Minecraft.getInstance(), rider, steeringYaw, steeringPitch);
        }
        LOGGER.info(
                "[Mod Compat][Horse Steering] stage={} tick={} steeringYaw={} steeringPitch={} "
                        + "aimYaw={} horseYaw={} keys={} packetSent={}",
                stage,
                rider.tickCount,
                steeringYaw,
                steeringPitch,
                aim == null ? "n/a" : aim.yaw(),
                rider.getVehicle().getYRot(),
                describeControls(Minecraft.getInstance()),
                sendPacket
        );
    }

    /**
     * Updates only the rider model's body/head split while preserving the live rider yaw.
     * Used while WASD is held so a release-grace cleanup cannot pin the movement heading.
     */
    private static void updateMountedSteeringModelPose(Entity rider) {
        if (!(rider instanceof LivingEntity living) || !isMountedOnHorse(rider)) {
            return;
        }
        AimRotation aim = readMountedOrbitAim(rider);
        living.setYBodyRot(getMountedSteeringYaw(rider));
        if (aim != null) {
            living.setYHeadRot(aim.yaw());
        }
    }

    /**
     * startAttack can rotate the rider toward the crosshair even when no entity is hit.
     * Restore the independently captured steering yaw as soon as the click handler returns,
     * except when the player is actively changing the horse's heading with WASD.
     */
    public static void restoreMountedSteeringAfterAttackInput() {
        Minecraft minecraft = Minecraft.getInstance();
        Entity rider = minecraft.player;
        if (rider == null || !isMountedOnHorse(rider)
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        boolean combatActive = updateMountedCombatState(rider);
        if (!combatActive) {
            return;
        }
        updateMountedSteeringRotation(rider, true);
        if (isMountedSteeringInputActive(minecraft)) {
            // Do not push the pre-attack rider yaw back over a new WASD steering turn.
            // Keep the body on the latest captured movement heading and the head on Orbit aim.
            refreshMountedCombatHeading(rider);
            updateMountedSteeringModelPose(rider);
            LOGGER.info(
                    "[Mod Compat][Horse Steering] stage=START_ATTACK_STEERING_INPUT_PRESERVED tick={} "
                            + "steeringYaw={} riderYaw={} keys={}",
                    rider.tickCount,
                    getMountedSteeringYaw(rider),
                    rider.getYRot(),
                    describeControls(minecraft)
            );
            return;
        }
        restoreMountedSteeringPose(rider, "START_ATTACK_STEERING_RESTORED", true);
    }

    /**
     * Releases only the horse-heading lock. The short combat state remains alive for aim and
     * animation compatibility, while both client and modded server resume normal riding rotation.
     */
    private static void releaseMountedHorseHeadingLock(Entity rider) {
        Minecraft minecraft = Minecraft.getInstance();
        if (rider == null || rider != minecraft.player) {
            return;
        }

        MountedCombatState current = mountedCombatState;
        boolean wasLocked = mountedHorseHeadingLocked;
        if (isMountedOnHorse(rider)
                && current != null
                && current.vehicle() == rider.getVehicle()) {
            Entity horse = rider.getVehicle();
            float liveHorseYaw = horse.getYRot();
            float liveHorsePitch = horse.getXRot();

            // Keep the packet/action grace state, but refresh its mount heading so a new
            // attack during that window restores the horse's actual current direction.
            mountedCombatState = new MountedCombatState(
                    horse,
                    liveHorseYaw,
                    liveHorsePitch,
                    current.aimYaw(),
                    current.aimPitch(),
                    current.expiryTick()
            );
            if (rider instanceof Player player) {
                MountedHorseCombatState.releaseHeadingLock(player);
            }
        }

        mountedHorseHeadingLocked = false;
        if (wasLocked) {
            MountedCombatReleasePayload.sendIfSupported();
            LOGGER.info(
                    "[Mod Compat][Horse Steering] stage=HEADING_UNLOCKED tick={} "
                            + "keys={} horse={} horseRotation=({}, {}) "
                            + "reason=action_input_released_normal_steering_restored",
                    rider.tickCount,
                    describeControls(minecraft),
                    describeEntity(rider.getVehicle()),
                    rider.getVehicle() == null ? "n/a" : rider.getVehicle().getYRot(),
                    rider.getVehicle() == null ? "n/a" : rider.getVehicle().getXRot()
            );
        }
    }

    /** Keeps the local rider model facing Swivel's crosshair without sending that yaw as movement. */
    public static void tickAimLock(Entity player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player == null || player != minecraft.player
                || minecraft.screen != null
                || !ModList.get().isLoaded("swivel")) {
            return;
        }

        if (isMountedOnHorse(player)) {
            boolean actionInputActive = isMountedCombatInputActive(minecraft);
            if (actionInputActive) {
                updateMountedSteeringRotation(player, true);
                AimRotation aim = readMountedOrbitAim(player);
                if (aim != null) {
                    extendMountedCombatState(player, MOUNTED_ACTION_RELEASE_GRACE_TICKS, aim);
                }
            }

            boolean combatStateActive = actionInputActive || updateMountedCombatState(player);
            if (combatStateActive) {
                boolean steeringInputActive = isMountedSteeringInputActive(minecraft);
                updateMountedSteeringRotation(player, true);
                if (steeringInputActive) {
                    // A fixed release-grace yaw was suppressing the very WASD turn that
                    // should update the horse. Let Swivel's independent movement heading
                    // reach the rider; the Entity.setYRot gate still keeps camera aim away
                    // from the horse, and this cached yaw is sent to the server below.
                    refreshMountedCombatHeading(player);
                    updateMountedSteeringModelPose(player);
                } else {
                    restoreMountedSteeringPose(
                            player,
                            actionInputActive ? "LOCAL_PLAYER_TICK_DURING_ATTACK" : "LOCAL_PLAYER_TICK_RELEASE_GRACE",
                            false
                    );
                }
                if (actionInputActive || steeringInputActive) {
                    logMountedSteeringSnapshot(
                            actionInputActive ? "LOCAL_PLAYER_TICK_DURING_ATTACK" : "LOCAL_PLAYER_TICK_RELEASE_GRACE",
                            player
                    );
                }
            } else {
                resetMountedSteeringRotation();
            }
            return;
        }

        if (!isAimLockActive(minecraft)) {
            return;
        }

        AimRotation aim = readOrbitAim(player);
        if (aim == null) {
            return;
        }

        applyRotation(player, aim.yaw(), aim.pitch());
        sendRotationPacket(minecraft, player, aim.yaw(), aim.pitch());
    }

    /**
     * Keeps Orbit Camera aim out of horse movement packets. The rider's local pose may face
     * the crosshair, but the server must continue receiving the mount's actual heading.
     */
    public static void alignMovementPacket(ServerboundMovePlayerPacket packet) {
        if (Boolean.TRUE.equals(SENDING_MOUNTED_ACTION_ROTATION.get())) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (packet == null || minecraft.screen != null || !packet.hasRotation()) {
            return;
        }

        Entity player = minecraft.player;
        if (player == null) {
            return;
        }

        if (isMountedOnHorse(player)) {
            boolean actionInputActive = isMountedCombatInputActive(minecraft);
            boolean combatStateActive = isMountedCombatActive(player);
            updateMountedSteeringRotation(player, actionInputActive || combatStateActive);
            if (actionInputActive) {
                beginMountedCombatAction(player);
            }
            if (!isMountedCombatActive(player)) {
                return;
            }

            if (!actionInputActive && isMountedSteeringInputActive(minecraft)) {
                refreshMountedCombatHeading(player);
            }

            // Do not send Swivel's temporary attack aim as the rider's persistent mount
            // heading. Send the separately captured steering rotation with each movement packet.
            SwivelServerboundMovementPacketAccessor accessor =
                    (SwivelServerboundMovementPacketAccessor) (Object) packet;
            float packetYawBefore = accessor.modcompat$getYRot();
            float packetPitchBefore = accessor.modcompat$getXRot();
            updateMountedSteeringRotation(player, true);
            float yaw = getMountedSteeringYaw(player);
            float pitch = getMountedSteeringPitch(player);
            accessor.modcompat$setYRot(yaw);
            accessor.modcompat$setXRot(pitch);
            if (lastMovementPacketLogTick == Integer.MIN_VALUE
                    || player.tickCount < lastMovementPacketLogTick
                    || player.tickCount - lastMovementPacketLogTick >= 4) {
                lastMovementPacketLogTick = player.tickCount;
                LOGGER.info(
                        "[Mod Compat][Horse Steering] stage=MOVEMENT_PACKET_REWRITE tick={} "
                                + "keys={} packetBefore=({}, {}) packetAfter=({}, {}) "
                                + "liveHorseRot=({}, {}) savedCombatState={} horseMotion={} "
                                + "explanation=movement_packet_rotation_replaced_with_captured_rider_steering_heading",
                        player.tickCount,
                        describeControls(minecraft),
                        packetYawBefore, packetPitchBefore,
                        yaw, pitch,
                        player.getVehicle().getYRot(), player.getVehicle().getXRot(),
                        describeCombatState(player.getVehicle()),
                        describeMotion(player.getVehicle())
                );
            }
            return;
        }

        if (!isAimLockActive(minecraft)) {
            return;
        }

        AimRotation aim = readOrbitAim(player);
        if (aim == null) {
            return;
        }

        SwivelServerboundMovementPacketAccessor accessor =
                (SwivelServerboundMovementPacketAccessor) (Object) packet;
        accessor.modcompat$setYRot(aim.yaw());
        accessor.modcompat$setXRot(aim.pitch());
    }

    public static boolean isMountedOnHorse(Entity entity) {
        return entity != null && entity.getVehicle() instanceof AbstractHorse;
    }

    /**
     * Starts/extends the independent rider-aim window for a discrete action such as a melee swing
     * or charged-spell release. It is intentionally tied to the current horse, not to the mouse
     * button alone, so the state survives short animation/release tails.
     */
    public static void beginMountedCombatAction(Entity rider) {
        if (!isMountedOnHorse(rider)) {
            return;
        }
        AimRotation aim = readMountedOrbitAim(rider);
        if (aim != null) {
            extendMountedCombatState(rider, MOUNTED_MELEE_RELEASE_GRACE_TICKS, aim);
        }
    }

    /** Captures the initial bow/crossbow/trident aim before its first use-item packet. */
    public static void beginMountedWeaponUse(Entity rider) {
        if (!isMountedOnHorse(rider)) {
            return;
        }
        AimRotation aim = readMountedOrbitAim(rider);
        if (aim != null) {
            extendMountedCombatState(rider, MOUNTED_ACTION_RELEASE_GRACE_TICKS, aim);
        }
    }

    /** True while an attack, aimed weapon use, spell cast or its release animation owns the rider. */
    public static boolean isMountedCombatActive(Entity rider) {
        return updateMountedCombatState(rider);
    }

    /**
     * Sends the Orbit angle immediately before an attack/use-release packet, then restores
     * the saved horse heading after that action packet has been queued. The three packets stay
     * ordered on the same connection, so the server handles the action with aim rotation but
     * ticks the horse with its original steering rotation.
     */
    public static void beginMountedActionPacketRotation() {
        Minecraft minecraft = Minecraft.getInstance();
        Entity rider = minecraft.player;
        if (rider == null || !isMountedOnHorse(rider)
                || MOUNTED_ACTION_PACKET_ROTATION.get() != null) {
            return;
        }
        boolean actionInputActive = isMountedCombatInputActive(minecraft);
        boolean combatStateActive = isMountedCombatActive(rider);
        updateMountedSteeringRotation(rider, actionInputActive || combatStateActive);
        if (actionInputActive || !combatStateActive) {
            beginMountedCombatAction(rider);
        }
        if (!isMountedCombatActive(rider)) {
            return;
        }

        MountedCombatState state = mountedCombatState;
        if (state == null || state.vehicle() != rider.getVehicle()) {
            return;
        }

        updateMountedSteeringRotation(rider, true);
        AimRotation liveAim = readMountedOrbitAim(rider);
        float actionYaw = liveAim != null ? liveAim.yaw() : state.aimYaw();
        float actionPitch = liveAim != null ? liveAim.pitch() : state.aimPitch();
        // Send aim only around the action packet, then restore the rider's independently
        // captured steering yaw so the server can keep turning the horse normally.
        MountedActionPacketRotation packetRotation = new MountedActionPacketRotation(
                state.vehicle(),
                getMountedSteeringYaw(rider),
                getMountedSteeringPitch(rider),
                actionYaw,
                actionPitch
        );
        MOUNTED_ACTION_PACKET_ROTATION.set(packetRotation);
        LOGGER.info(
                "[Mod Compat][Horse Steering] stage=ACTION_PACKET_BEGIN tick={} keys={} "
                        + "temporaryAttackRotation=(yaw={},pitch={}) restoreRotation=(yaw={},pitch={}) "
                        + "liveHorseRotation=({}, {}) horseMotion={} combatState={}",
                rider.tickCount,
                describeControls(minecraft),
                packetRotation.aimYaw(), packetRotation.aimPitch(),
                packetRotation.vehicleYaw(), packetRotation.vehiclePitch(),
                state.vehicle().getYRot(), state.vehicle().getXRot(),
                describeMotion(state.vehicle()),
                describeCombatState(state.vehicle())
        );
        sendMountedActionRotation(packetRotation.aimYaw(), packetRotation.aimPitch());
    }

    /** Completes the packet sandwich by restoring the horse's steering angle. */
    public static void endMountedActionPacketRotation() {
        MountedActionPacketRotation packetRotation = MOUNTED_ACTION_PACKET_ROTATION.get();
        if (packetRotation == null) {
            return;
        }

        MOUNTED_ACTION_PACKET_ROTATION.remove();
        Minecraft minecraft = Minecraft.getInstance();
        Entity rider = minecraft.player;
        LOGGER.info(
                "[Mod Compat][Horse Steering] stage=ACTION_PACKET_RESTORE tick={} keys={} "
                        + "restoreRotation=(yaw={},pitch={}) liveHorseRotation=({}, {}) "
                        + "horseMotion={} restoreReason=after_action_packet_queued",
                rider == null ? -1 : rider.tickCount,
                describeControls(minecraft),
                packetRotation.vehicleYaw(), packetRotation.vehiclePitch(),
                packetRotation.vehicle().getYRot(), packetRotation.vehicle().getXRot(),
                describeMotion(packetRotation.vehicle())
        );
        sendMountedActionRotation(
                packetRotation.vehicleYaw(),
                packetRotation.vehiclePitch()
        );
    }

    public static boolean isSendingMountedActionRotationPacket() {
        return Boolean.TRUE.equals(SENDING_MOUNTED_ACTION_ROTATION.get());
    }

    private static void sendMountedActionRotation(float yaw, float pitch) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (player == null) {
            return;
        }

        SENDING_MOUNTED_ACTION_ROTATION.set(Boolean.TRUE);
        try {
            sendRotationPacket(minecraft, player, yaw, pitch);
        } finally {
            SENDING_MOUNTED_ACTION_ROTATION.remove();
        }
    }

    /**
     * Captures the horse's heading before Swivel changes the rider's rotation. Repeated calls only
     * extend the active window: they never replace the original heading with the aimed direction.
     */
    public static void captureMountedAttackHeading(Entity rider) {
        updateMountedCombatState(rider);
    }

    public static void captureMountedAttackHeading(Entity rider, boolean force) {
        if (force) {
            beginMountedCombatAction(rider);
        } else {
            updateMountedCombatState(rider);
        }
    }

    private static void extendMountedCombatState(Entity rider, int graceTicks) {
        AimRotation aim = readMountedOrbitAim(rider);
        extendMountedCombatState(rider, graceTicks, aim);
    }

    private static void extendMountedCombatState(
            Entity rider, int graceTicks, AimRotation aim) {
        Minecraft minecraft = Minecraft.getInstance();
        if (rider == null || rider != minecraft.player || minecraft.screen != null
                || !isMountedOnHorse(rider) || aim == null
                || !isOrbitThirdPersonActive(rider)) {
            return;
        }

        float aimYaw = aim.yaw();
        float aimPitch = aim.pitch();
        Entity vehicle = rider.getVehicle();
        // The steering pose is independent from the current Orbit aim. Send both to the
        // logical server so its horse tick never interprets the temporary attack yaw as input.
        float steeringYaw = getMountedSteeringYaw(rider);
        float steeringPitch = getMountedSteeringPitch(rider);
        MountedCombatState current = mountedCombatState;
        boolean sameActiveVehicle = current != null
                && current.vehicle() == vehicle
                && rider.tickCount <= current.expiryTick();
        float horseYaw = vehicle.getYRot();
        float horsePitch = vehicle.getXRot();

        mountedHorseHeadingLocked = false;
        if (rider instanceof Player player) {
            MountedHorseCombatState.begin(
                    player, graceTicks, aimYaw, aimPitch, steeringYaw, steeringPitch
            );
        }

        if (!sameActiveVehicle) {
            mountedCombatState = new MountedCombatState(
                    vehicle,
                    horseYaw,
                    horsePitch,
                    aimYaw,
                    aimPitch,
                    rider.tickCount + graceTicks
            );
        } else {
            mountedCombatState = new MountedCombatState(
                    vehicle,
                    horseYaw,
                    horsePitch,
                    aimYaw,
                    aimPitch,
                    Math.max(current.expiryTick(), rider.tickCount + graceTicks)
            );
        }

        // Include the separate steering heading in the payload. The server-side
        // getRiddenRotation hook consumes this value while the rider is aimed at a target.
        MountedCombatStatePayload.sendIfSupported(
                aimYaw, aimPitch, steeringYaw, steeringPitch
        );
    }

    /**
     * Resolves the mounted action from real client state. This covers vanilla entity swings,
     * held bows/crossbows/tridents, Spell Engine hotbar casts, and RPG Series skill attacks.
     */
    private static boolean isMountedCombatInputActive(Minecraft minecraft) {
        Entity player = minecraft.player;
        return player != null
                && minecraft.screen == null
                && isMountedOnHorse(player)
                && isOrbitThirdPersonActive(player)
                // Match ShoulderSurfing: the attack button is active even when swinging into air.
                && (minecraft.options.keyAttack.isDown() || isAimLockActive(minecraft));
    }

    private static boolean isAimedWeaponInUse(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isUsingItem()) {
            return false;
        }

        UseAnim animation = living.getUseItem().getUseAnimation();
        return animation == UseAnim.BOW
                || animation == UseAnim.CROSSBOW
                || animation == UseAnim.SPEAR;
    }

    private static boolean updateMountedCombatState(Entity rider) {
        Minecraft minecraft = Minecraft.getInstance();
        MountedCombatState current = mountedCombatState;
        if (rider == null || rider != minecraft.player || minecraft.screen != null
                || !isMountedOnHorse(rider) || !isOrbitThirdPersonActive(rider)) {
            mountedCombatState = null;
            mountedHorseHeadingLocked = false;
            if (rider instanceof Player player) {
                MountedHorseCombatState.clear(player);
            }
            return false;
        }

        if (isMountedCombatInputActive(minecraft)) {
            extendMountedCombatState(rider, MOUNTED_ACTION_RELEASE_GRACE_TICKS);
            current = mountedCombatState;
        }

        if (current == null || current.vehicle() != rider.getVehicle()) {
            mountedCombatState = null;
            mountedHorseHeadingLocked = false;
            return false;
        }

        if (rider.tickCount > current.expiryTick()) {
            mountedCombatState = null;
            mountedHorseHeadingLocked = false;
            restoreMountedRiderPose(rider, current);
            if (rider instanceof Player player) {
                MountedHorseCombatState.clear(player);
            }
            return false;
        }

        return true;
    }

    /**
     * On release, put the rider back on the horse's heading before normal vehicle passenger
     * rotation runs again. Keep the rider's pitch so looking up/down does not unexpectedly snap.
     */
    private static void restoreMountedRiderPose(Entity rider, MountedCombatState state) {
        if (rider == null || rider != Minecraft.getInstance().player
                || rider.getVehicle() != state.vehicle()) {
            return;
        }

        float yaw = state.vehicle().getYRot();
        float pitch = rider.getXRot();
        rider.setYRot(yaw);
        rider.yRotO = yaw;
        if (rider instanceof LivingEntity living) {
            living.setYHeadRot(yaw);
            living.setYBodyRot(yaw);
        }
        sendRotationPacket(Minecraft.getInstance(), rider, yaw, pitch);
        resetMountedSteeringRotation();
        LOGGER.info(
                "[Mod Compat][Horse Steering] stage=RIDER_POSE_RESTORED tick={} "
                        + "restoredYaw={} horseYaw={} previousAimYaw={} expiryTick={} "
                        + "reason=mounted_action_release_grace_expired",
                rider.tickCount,
                yaw,
                state.vehicle().getYRot(),
                state.aimYaw(),
                state.expiryTick()
        );
    }

    /**
     * Blocks direct Swivel yaw writes to the local horse while an action is active. The captured
     * vehicle yaw is also returned from getRiddenRotation, covering vanilla's normal rider steering
     * path. Both hooks are needed because mods can write the mount rotation through either route.
     */
    public static boolean shouldPreserveMountedVehicleYaw(Entity entity, float requestedYaw) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity rider = minecraft.player;
        if (entity == null || rider == null || rider.getVehicle() != entity
                || !(entity instanceof AbstractHorse)
                || !ModList.get().isLoaded("swivel")) {
            return false;
        }

        boolean actionInputActive = isMountedCombatInputActive(minecraft);
        if (actionInputActive) {
            beginMountedCombatAction(rider);
        }
        boolean stateActive = updateMountedCombatState(rider);
        MountedCombatState state = mountedCombatState;
        // Swivel's Orbit aim changes every frame while the attack/release window remains active.
        // Comparing only with state.aimYaw() (captured when the click began) lets a later camera
        // yaw through and turns the horse toward the crosshair. Compare against the live camera
        // yaw instead; independent WASD steering remains allowed whenever it differs from that aim.
        float steeringYaw = getMountedSteeringYaw(rider);
        AimRotation liveAim = readMountedOrbitAim(rider);
        float combatAimYaw = liveAim != null ? liveAim.yaw() : state == null ? Float.NaN : state.aimYaw();
        boolean steeringInputActive = isMountedSteeringInputActive(minecraft);
        // Identify Swivel's direct camera-facing write independently from steering input.
        boolean requestedAimYaw = stateActive && state != null
                && state.vehicle() == entity
                && Float.isFinite(combatAimYaw)
                && Math.abs(net.minecraft.util.Mth.wrapDegrees(requestedYaw - combatAimYaw)) < 1.0F
                && Math.abs(net.minecraft.util.Mth.wrapDegrees(steeringYaw - combatAimYaw)) >= 1.0F;

        // A camera-facing write is never a steering update, even while WASD is held.
        // The steering yaw is captured separately from the rider pose; overwriting it here
        // would make the next horse tick and movement packet turn toward the attack direction.
        boolean preserve = requestedAimYaw;
        boolean shouldLogYawGate = preserve
                ? lastHorseYawWriteLogTick != rider.tickCount
                : lastHorseYawWriteLogTick == Integer.MIN_VALUE
                || rider.tickCount < lastHorseYawWriteLogTick
                || rider.tickCount - lastHorseYawWriteLogTick >= 4;
        if (shouldLogYawGate) {
            lastHorseYawWriteLogTick = rider.tickCount;
            LOGGER.info(
                    "[Mod Compat][Horse Steering] stage=HORSE_SET_Y_ROT_GATE tick={} "
                            + "decision={} reason={} requestedYaw={} currentHorseYaw={} "
                            + "keys={} actionInputActive={} steeringInputActive={} liveOrbitAimYaw={} steeringYaw={} savedCombatState={} horseMotion={} caller={}",
                    rider.tickCount,
                    preserve ? "CANCELLED" : "ALLOWED",
                    preserve ? "temporary_orbit_attack_aim_is_not_steering_heading" : "independent_steering_rotation_allowed",
                    requestedYaw,
                    entity.getYRot(),
                    describeControls(minecraft),
                    actionInputActive,
                    steeringInputActive,
                    liveAim == null ? "n/a" : liveAim.yaw(),
                    steeringYaw,
                    describeCombatState(entity),
                    describeMotion(entity),
                    describeRotationCallers()
            );
        }
        return preserve;
    }

    /** Rotation supplied to vanilla while the rider is in independent combat-aim mode. */
    public static Vec2 mountedHorseRiddenRotation(Entity vehicle, Entity rider) {
        if (!mountedHorseHeadingLocked || !updateMountedCombatState(rider)) {
            return null;
        }

        MountedCombatState current = mountedCombatState;
        if (current == null || current.vehicle() != vehicle) {
            return null;
        }
        return new Vec2(current.vehiclePitch(), current.vehicleYaw());
    }

    private static boolean hasActiveMountedAttackHeading(Entity entity) {
        return isMountedCombatActive(entity);
    }

    /** Camera pitch used only by Better Combat's temporary mounted attack hitbox. */
    public static float mountedOrbitAttackPitch(float originalPitch) {
        float[] aim = mountedOrbitAttackAngles();
        return aim == null ? originalPitch : aim[0];
    }

    /** Camera yaw used only by Better Combat's temporary mounted attack hitbox. */
    public static float mountedOrbitAttackYaw(float originalYaw) {
        float[] aim = mountedOrbitAttackAngles();
        return aim == null ? originalYaw : aim[1];
    }

    private static float[] mountedOrbitAttackAngles() {
        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (!hasActiveMountedAttackHeading(player)) {
            return null;
        }

        var camera = minecraft.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.getEntity() != player) {
            return null;
        }

        var look = camera.getLookVector();
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, horizontal));
        float yaw = (float) (Math.toDegrees(Math.atan2(look.z, look.x)) - 90.0);
        if (!Float.isFinite(pitch) || !Float.isFinite(yaw)) {
            return null;
        }
        return new float[]{pitch, yaw};
    }

    private static boolean isAimLockActive(Minecraft minecraft) {
        Entity player = minecraft.player;
        if (player == null || minecraft.screen != null
                || !ModList.get().isLoaded("swivel")) {
            return false;
        }

        boolean meleeTargetHeld = minecraft.options.keyAttack.isDown()
                && minecraft.hitResult != null
                && minecraft.hitResult.getType() != HitResult.Type.MISS;
        boolean aimedWeaponInUse = isAimedWeaponInUse(player);
        boolean spellEngineLoaded = ModList.get().isLoaded("spell_engine");
        boolean spellKeyHeld = spellEngineLoaded && isSpellHotbarKeyHeld(minecraft);
        boolean skillAttackActive = spellEngineLoaded && hasActiveSkillAttack(player);
        boolean spellTargeting = SPELL_TARGET_SCOPE.get() != null
                && SPELL_TARGET_SCOPE.get().entity == player;

        return meleeTargetHeld || aimedWeaponInUse || spellKeyHeld
                || skillAttackActive || spellTargeting;
    }

    private static boolean hasActiveSkillAttack(Entity player) {
        try {
            return invokeNoArg(player, "getCurrentSkillAttack") != null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static boolean isSpellHotbarKeyHeld(Minecraft minecraft) {
        try {
            Class<?> hotbarClass = Class.forName(
                    "net.spell_engine.client.input.SpellHotbar",
                    false,
                    SwivelAimBridge.class.getClassLoader());
            Object hotbar = hotbarClass.getField("INSTANCE").get(null);
            Object slotsValue = hotbarClass.getField("slots").get(hotbar);
            if (!(slotsValue instanceof Iterable<?> slots)) {
                return false;
            }

            for (Object slot : slots) {
                if (slot == null) {
                    continue;
                }

                Object spell = invokeNoArg(slot, "spell");
                if (spell == null || isSpellCoolingDown(minecraft.player, spell)) {
                    continue;
                }

                Object keyBinding = invokeWithCompatibleArgument(
                        slot, "getKeyBinding", minecraft.options);
                if (keyBinding != null && isKeyDown(keyBinding)) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Spell Engine is optional. Its absence must not affect vanilla sword attacks.
        }
        return false;
    }

    private static boolean isSpellCoolingDown(Entity player, Object spellEntry) {
        try {
            Object cooldownManager = invokeNoArg(player, "getCooldownManager");
            if (cooldownManager == null) {
                return false;
            }

            for (Method method : cooldownManager.getClass().getMethods()) {
                if (!method.getName().equals("isCoolingDown")
                        || method.getParameterCount() != 1
                        || !method.getParameterTypes()[0].isInstance(spellEntry)) {
                    continue;
                }
                return Boolean.TRUE.equals(method.invoke(cooldownManager, spellEntry));
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Treat an unavailable cooldown API as not cooling down.
        }
        return false;
    }

    private static boolean isKeyDown(Object keyBinding) {
        for (String methodName : new String[]{"isDown", "isPressed"}) {
            try {
                Object value = keyBinding.getClass().getMethod(methodName).invoke(keyBinding);
                if (value instanceof Boolean pressed) {
                    return pressed;
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Try the alternate mapping name.
            }
        }
        return false;
    }

    private static Object invokeNoArg(Object receiver, String methodName)
            throws ReflectiveOperationException {
        return receiver.getClass().getMethod(methodName).invoke(receiver);
    }

    private static Object invokeWithCompatibleArgument(
            Object receiver, String methodName, Object argument)
            throws ReflectiveOperationException {
        for (Method method : receiver.getClass().getMethods()) {
            if (method.getName().equals(methodName)
                    && method.getParameterCount() == 1
                    && method.getParameterTypes()[0].isInstance(argument)) {
                return method.invoke(receiver, argument);
            }
        }
        return null;
    }

    /**
     * Spell Engine's melee momentum is calculated from the player's body yaw. With Swivel's
     * Orbit Camera, replace only the forward-momentum vector applied by a melee skill.
     */
    public static double spellEngineMeleeMomentumX(Entity entity, double original) {
        return spellEngineMeleeMomentumComponent(entity, original, true);
    }

    public static double spellEngineMeleeMomentumZ(Entity entity, double original) {
        return spellEngineMeleeMomentumComponent(entity, original, false);
    }

    private static double spellEngineMeleeMomentumComponent(
            Entity entity, double original, boolean xAxis) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player
                || !ModList.get().isLoaded("swivel")
                || !ModList.get().isLoaded("spell_engine")
                || !isSpellEngineMeleeActivation()) {
            return original;
        }

        float momentum = currentMeleeMomentum(entity);
        if (!Float.isFinite(momentum) || momentum <= 0.0F) {
            return original;
        }

        boolean mounted = isMountedOnHorse(entity);
        AimRotation aim = mounted ? readMountedOrbitAim(entity) : readOrbitAim(entity);
        if (aim == null) {
            return original;
        }

        if (xAxis) {
            if (mounted) {
                extendMountedCombatState(entity, MOUNTED_MELEE_RELEASE_GRACE_TICKS, aim);
            } else {
                applyRotation(entity, aim.yaw(), aim.pitch());
                sendRotationPacket(minecraft, entity, aim.yaw(), aim.pitch());
            }
        }

        double component = xAxis
                ? -Math.sin(Math.toRadians(aim.yaw()))
                : Math.cos(Math.toRadians(aim.yaw()));
        return component * momentum;
    }

    public static void end(Entity cameraEntity, ItemEntity targetedItem) {
        boolean pickupAction = Boolean.TRUE.equals(PICKUP_ACTION.get());
        PICKUP_ACTION.remove();

        boolean shouldRestore = Boolean.TRUE.equals(AIM_STARTED.get());
        AIM_STARTED.remove();

        Minecraft minecraft = Minecraft.getInstance();
        if (!shouldRestore || cameraEntity != minecraft.player) {
            return;
        }

        if (pickupAction && targetedItem != null) {
            // Close Swivel's temporary aim scope first, then set the exact player-eye angle
            // that the server-side Interactic raycast will use for PickupPayload validation.
            Vec3 delta = targetedItem.getBoundingBox().getCenter()
                    .subtract(cameraEntity.getEyePosition(1.0F));
            double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
            float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
            float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));

            endSwivelAim();
            applyRotation(cameraEntity, yaw, pitch);
            sendRotationPacket(minecraft, cameraEntity, yaw, pitch);
            return;
        }

        endSwivelAim();
    }

    /**
     * Reads the rendered camera direction directly. Swivel's Orbit Camera already owns the
     * main Camera rotation; the player's entity yaw intentionally remains the horse heading.
     * Do not use SwivelRuntime reflection here: combat aim must not depend on private APIs.
     */
    private static AimRotation readOrbitAim(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return null;
        }

        var camera = minecraft.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.getEntity() != entity) {
            return null;
        }

        var look = camera.getLookVector();
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, horizontal));
        float yaw = (float) (Math.toDegrees(Math.atan2(look.z, look.x)) - 90.0);
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            return null;
        }

        rememberParticleAim(entity, yaw, pitch);
        return new AimRotation(yaw, pitch);
    }

    /** True only when the rendered camera belongs to active Swivel Orbit in third person. */
    private static boolean isOrbitThirdPersonActive(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player || minecraft.screen != null
                || !ModList.get().isLoaded("swivel")
                || minecraft.options.getCameraType().isFirstPerson()) {
            return false;
        }

        var camera = minecraft.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.getEntity() != entity) {
            return false;
        }

        resolveApi();
        Method active = activeMethod;
        if (active == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(active.invoke(null));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static AimRotation readMountedOrbitAim(Entity entity) {
        return isOrbitThirdPersonActive(entity) ? readOrbitAim(entity) : null;
    }

    private static void rememberParticleAim(Entity entity, float yaw, float pitch) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player) {
            return;
        }
        cachedParticleSource = entity;
        cachedParticleYaw = yaw;
        cachedParticlePitch = pitch;
        cachedParticleAimExpiryTick = entity.tickCount + 40;
    }

    private static AimRotation cachedParticleAim(Entity sourceEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (player == null || sourceEntity != player || sourceEntity != cachedParticleSource
                || player.tickCount > cachedParticleAimExpiryTick) {
            return null;
        }
        return new AimRotation(cachedParticleYaw, cachedParticlePitch);
    }

    /** Samples Orbit Camera for local-player particles emitted by Spell Engine. */
    public static float[] localPlayerParticleRotation(
            Entity sourceEntity, float originalYaw, float originalPitch) {
        Minecraft minecraft = Minecraft.getInstance();
        if (sourceEntity == null || sourceEntity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return new float[]{originalYaw, originalPitch};
        }

        AimRotation aim = readOrbitAim(sourceEntity);
        if (aim == null) {
            return new float[]{originalYaw, originalPitch};
        }
        return new float[]{aim.yaw(), aim.pitch()};
    }

    public static float particleYaw(Entity sourceEntity, float originalYaw) {
        AimRotation aim = cachedParticleAim(sourceEntity);
        return aim != null ? aim.yaw() : originalYaw;
    }

    public static float particlePitch(Entity sourceEntity, float originalPitch) {
        AimRotation aim = cachedParticleAim(sourceEntity);
        return aim != null ? aim.pitch() : originalPitch;
    }

    private static boolean isSpellEngineMeleeActivation() {
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            if ("onAttackActivated".equals(frame.getMethodName())
                    && frame.getClassName().endsWith(".LocalPlayer")) {
                return true;
            }
        }
        return false;
    }

    private static float currentMeleeMomentum(Entity entity) {
        try {
            Method getter = entity.getClass().getMethod("getCurrentSkillAttack");
            Object activeAttack = getter.invoke(entity);
            if (activeAttack == null) {
                return 0.0F;
            }

            Object attack = activeAttack.getClass().getField("attack").get(activeAttack);
            Object momentum = attack.getClass().getMethod("forward_momentum").invoke(attack);
            return momentum instanceof Number number ? number.floatValue() : 0.0F;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return 0.0F;
        }
    }

    private static boolean startSwivelAim() {
        resolveApi();
        Method active = activeMethod;
        Method beginAim = beginAimMethod;
        if (active == null || beginAim == null) {
            return false;
        }

        try {
            boolean orbitActive = Boolean.TRUE.equals(active.invoke(null));
            if (!orbitActive) {
                return false;
            }
            beginAim.invoke(null, 1.0F);
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static void endSwivelAim() {
        Method endAim = endAimMethod;
        if (endAim == null) {
            return;
        }

        try {
            endAim.invoke(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Swivel is optional; there is no fallback rotation to restore.
        }
    }

    private static void applyRotation(Entity entity, float yaw, float pitch) {
        entity.setYRot(yaw);
        entity.setXRot(pitch);
        entity.yRotO = yaw;
        entity.xRotO = pitch;
        if (entity instanceof LivingEntity livingEntity) {
            livingEntity.setYHeadRot(yaw);
            livingEntity.setYBodyRot(yaw);
        }
    }

    private static void sendRotationPacket(
            Minecraft minecraft, Entity entity, float yaw, float pitch) {
        try {
            var connection = minecraft.getConnection();
            if (connection != null) {
                connection.send(new ServerboundMovePlayerPacket.Rot(
                        yaw, pitch, entity.onGround()));
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Keep the compatibility layer optional and avoid interrupting the original action.
        }
    }

    private static void resolveApi() {
        if (lookupComplete) {
            return;
        }

        synchronized (SwivelAimBridge.class) {
            if (lookupComplete) {
                return;
            }

            try {
                Class<?> runtime = Class.forName(
                        "dev.swivel.client.SwivelRuntime",
                        false,
                        SwivelAimBridge.class.getClassLoader());
                activeMethod = runtime.getMethod("active");
                beginAimMethod = runtime.getMethod("beginAim", float.class);
                endAimMethod = runtime.getMethod("endAim");
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Swivel is optional and may not expose this API in every version.
            } finally {
                lookupComplete = true;
            }
        }
    }
}
