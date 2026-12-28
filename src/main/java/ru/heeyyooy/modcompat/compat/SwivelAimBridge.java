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
    private static Method freeLookMethod;
    private static Method freeLookActiveMethod;
    private static Method freeLookLookingMethod;

    private static boolean mountedFirstPersonFreeLookWasActive;
    private static boolean mountedFirstPersonFreeLookWasLooking;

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
     * True while Swivel's first-person Free Look is active, including its smooth return.
     * The Free Look API is queried reflectively so Swivel remains an optional dependency and
     * older versions without this API continue to load.
     */
    public static boolean isFirstPersonFreeLookActive(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        return entity != null
                && entity == minecraft.player
                && minecraft.screen == null
                && minecraft.options.getCameraType().isFirstPerson()
                && ModList.get().isLoaded("swivel")
                && queryFreeLookState(false);
    }

    /**
     * Yaw for rendering the local player's first-person model during mounted Swivel Free Look.
     * Better Combat's Player Animator renders a third-person player model as the first-person
     * arm rig; that model otherwise inherits the horse-aligned body yaw. Override only the
     * LivingEntityRenderer setup yaw so the sword animation is oriented with the camera while
     * the real player and horse rotations remain untouched.
     */
    public static float mountedFreeLookRenderYaw(Entity entity, float originalYaw) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player
                || !isMountedFirstPersonFreeLookActive(entity)) {
            return originalYaw;
        }

        AimRotation aim = readMountedOrbitAim(entity);
        return aim == null ? originalYaw : aim.yaw();
    }

    /**
     * Free Look presentation changes intended for walking only. Mounted players keep their
     * hands, scope controls and HUD so they can aim and shoot around the mount.
     */
    public static boolean isOnFootFirstPersonFreeLookActive(Entity entity) {
        return isFirstPersonFreeLookActive(entity) && !entity.isPassenger();
    }

    /**
     * Presentation changes are suppressed while a use-item action is active. Swivel may keep
     * its Free Look state during a bow draw, but that does not grant the player an actual
     * free-look aiming mode; keep Punchy hands and weapon UI visible in that situation.
     */
    public static boolean isOnFootFirstPersonFreeLookPresentationActive(Entity entity) {
        return isOnFootFirstPersonFreeLookActive(entity) && !isAimedWeaponInUse(entity);
    }

    /**
     * Irons' Artifice's dynamic reticle must remain visible while mounted and while any
     * use-item action is active (for example, a bow draw can prevent Free Look from engaging).
     * It is hidden only in a genuine on-foot Free Look state.
     */
    public static boolean shouldHideIronsArtificeDynamicCrosshair(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player
                || entity.isPassenger() || entity.getVehicle() != null
                || !(entity instanceof LivingEntity living)
                || living.isUsingItem()) {
            return false;
        }

        return isFirstPersonFreeLookActive(entity);
    }

    /** True only while the Free Look key is held, not during the return animation. */
    private static boolean isFirstPersonFreeLookLooking(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        return entity != null
                && entity == minecraft.player
                && minecraft.screen == null
                && minecraft.options.getCameraType().isFirstPerson()
                && ModList.get().isLoaded("swivel")
                && queryFreeLookState(true);
    }

    /**
     * True during Swivel's smooth return after Alt is released. While this is active,
     * mouse input must not change the player's base rotation: FreeLook.advance() uses that
     * rotation as its moving target, which otherwise produces camera jitter when the mouse
     * is moved during the return animation.
     */
    public static boolean isFirstPersonFreeLookReturning(Entity entity) {
        return isFirstPersonFreeLookActive(entity)
                && !isFirstPersonFreeLookLooking(entity);
    }

    public static boolean isMountedFirstPersonFreeLookActive(Entity entity) {
        return isMountedOnHorse(entity) && isFirstPersonFreeLookActive(entity);
    }

    public static boolean isMountedFirstPersonFreeLookLooking(Entity entity) {
        return isMountedOnHorse(entity) && isFirstPersonFreeLookLooking(entity);
    }

    /**
     * Restores the vanilla Minecraft crosshair when Swivel would hide it during Free Look,
     * but only when the player is mounted on a horse or is actively drawing a ranged weapon.
     * The incoming vanilla value is respected so unrelated GUI/game-mode visibility rules
     * are not overridden.
     */
    public static boolean shouldRestoreVanillaFreeLookCrosshair(boolean vanilla) {
        if (!vanilla) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Entity player = minecraft.player;
        if (player == null || minecraft.screen != null
                || !minecraft.options.getCameraType().isFirstPerson()) {
            return false;
        }

        if (isMountedFirstPersonFreeLookActive(player)) {
            return true;
        }

        return isAimedWeaponInUse(player);
    }

    /**
     * Direction supplied to Irons' Artifice's local shot calculation and server packet.
     * Its InputHandler uses LocalPlayer.getLookAngle() for both paths; during mounted first-
     * person Free Look that is not necessarily the rendered camera direction.
     */
    public static Vec3 ironsArtificeShotDirection(Entity shooter, Vec3 fallback) {
        if (!isMountedFirstPersonFreeLookActive(shooter)) {
            return fallback;
        }

        Minecraft minecraft = Minecraft.getInstance();
        var camera = minecraft.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.getEntity() != shooter) {
            return fallback;
        }

        var look = camera.getLookVector();
        Vec3 direction = new Vec3(look.x, look.y, look.z);
        return direction.lengthSqr() > 1.0E-8D ? direction.normalize() : fallback;
    }

    private static boolean queryFreeLookState(boolean looking) {
        resolveApi();
        Method getter = freeLookMethod;
        Method method = looking ? freeLookLookingMethod : freeLookActiveMethod;
        if (getter == null || method == null) {
            return false;
        }

        try {
            Object freeLook = getter.invoke(null);
            return freeLook != null && Boolean.TRUE.equals(method.invoke(freeLook));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static boolean isMountedAimCameraActive(Entity entity) {
        return isOrbitThirdPersonActive(entity) || isMountedFirstPersonFreeLookActive(entity);
    }

    /**
     * Replaces the mounted crosshair target with a ray cast from the actual rendered camera.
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
                || !isMountedAimCameraActive(rider)) {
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
                        + "crosshairPick={} hitResultType={} hitLocation={} hitEntity={} rayToHitEntity={}",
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
                        + "playerRot=({}, {}) mountRot=({}, {}) orbitThirdPersonActive={} orbitAim={} "
                        + "rayToTarget={}",
                stage,
                player.tickCount,
                describeEntity(target),
                target == null ? "n/a" : String.format(Locale.ROOT, "%.3f", player.distanceTo(target)),
                player.getYRot(),
                player.getXRot(),
                player.getVehicle().getYRot(),
                player.getVehicle().getXRot(),
                isOrbitThirdPersonActive(player),
                describeAim(orbitAim),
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
                        + "playerRot=({}, {}) mountRot=({}, {}) orbitThirdPersonActive={} "
                        + "combatState={} packetRotation={}",
                stage,
                player.tickCount,
                targetEntityId,
                describeEntity(packetTarget),
                player.getYRot(),
                player.getXRot(),
                player.getVehicle().getYRot(),
                player.getVehicle().getXRot(),
                isOrbitThirdPersonActive(player),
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

    private record BetterCombatAttackExecution(
            Entity player,
            float originalYaw,
            float originalPitch,
            float originalYawO,
            float originalPitchO,
            float originalHeadYaw,
            float originalBodyYaw
    ) {
    }

    private static final ThreadLocal<MountedAttackExecution> MOUNTED_ATTACK_EXECUTION =
            new ThreadLocal<>();
    private static final ThreadLocal<MountedActionPacketRotation> MOUNTED_ACTION_PACKET_ROTATION =
            new ThreadLocal<>();
    private static final ThreadLocal<BetterCombatAttackExecution> BETTER_COMBAT_ATTACK_EXECUTION =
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

        extendMountedCombatState(rider, MOUNTED_MELEE_RELEASE_GRACE_TICKS, aim);
        if (MOUNTED_ATTACK_EXECUTION.get() != null) {
            return;
        }

        MOUNTED_ATTACK_EXECUTION.set(new MountedAttackExecution(
                rider, rider.getYRot(), rider.getXRot(), rider.yRotO, rider.xRotO));
        // Temporary yaw only for the synchronous attack calculation; camera pitch is untouched.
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

        rider.setYRot(execution.originalYaw());
        rider.setXRot(execution.originalPitch());
        rider.yRotO = execution.originalYawO();
        rider.xRotO = execution.originalPitchO();
    }

    /**
     * Temporarily exposes Swivel's actual camera aim to Better Combat's complete client attack
     * calculation. Better Combat calls TargetFinder and LocalPlayer.attack inside performAttack;
     * both must see the camera direction when Free Look points behind the horse.
     */
    public static void beginBetterCombatMountedAttack(Entity rider) {
        Minecraft minecraft = Minecraft.getInstance();
        if (rider == null || rider != minecraft.player || !isMountedOnHorse(rider)
                || !ModList.get().isLoaded("swivel")
                || BETTER_COMBAT_ATTACK_EXECUTION.get() != null) {
            return;
        }

        AimRotation aim = readMountedOrbitAim(rider);
        if (aim == null) {
            return;
        }

        extendMountedCombatState(rider, MOUNTED_MELEE_RELEASE_GRACE_TICKS, aim);
        LivingEntity living = rider instanceof LivingEntity entity ? entity : null;
        BETTER_COMBAT_ATTACK_EXECUTION.set(new BetterCombatAttackExecution(
                rider,
                rider.getYRot(),
                rider.getXRot(),
                rider.yRotO,
                rider.xRotO,
                living != null ? living.getYHeadRot() : rider.getYRot(),
                living != null ? living.yBodyRot : rider.getYRot()
        ));

        rider.setYRot(aim.yaw());
        rider.setXRot(aim.pitch());
        rider.yRotO = aim.yaw();
        rider.xRotO = aim.pitch();
        if (living != null) {
            living.setYHeadRot(aim.yaw());
            living.setYBodyRot(aim.yaw());
        }
    }

    /** Restores the horse-aligned rider rotation after Better Combat has queued its attack. */
    public static void endBetterCombatMountedAttack(Entity rider) {
        BetterCombatAttackExecution execution = BETTER_COMBAT_ATTACK_EXECUTION.get();
        if (execution == null || execution.player() != rider) {
            return;
        }
        BETTER_COMBAT_ATTACK_EXECUTION.remove();

        if (rider == null || rider != Minecraft.getInstance().player
                || !isMountedOnHorse(rider)) {
            return;
        }

        rider.setYRot(execution.originalYaw());
        rider.setXRot(execution.originalPitch());
        rider.yRotO = execution.originalYawO();
        rider.xRotO = execution.originalPitchO();
        if (rider instanceof LivingEntity living) {
            living.setYHeadRot(execution.originalHeadYaw());
            living.setYBodyRot(execution.originalBodyYaw());
        }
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

        if (isMountedCombatInputActive(minecraft)) {
            beginMountedCombatAction(player);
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
            if (isMountedFirstPersonFreeLookActive(player)) {
                AimRotation aim = readMountedOrbitAim(player);
                if (aim != null) {
                    extendMountedCombatState(player, MOUNTED_ACTION_RELEASE_GRACE_TICKS, aim);

                    // Keep the local rider's body aligned with the horse, not the free-look
                    // camera. Rotating a passenger body through the horse's rear-facing clamp
                    // can snap the first-person hand rig at the side/rear angle boundary.
                    Entity vehicle = player.getVehicle();
                    if (vehicle != null) {
                        applyRotation(player, vehicle.getYRot(), vehicle.getXRot());
                    }

                    mountedFirstPersonFreeLookWasLooking =
                            isMountedFirstPersonFreeLookLooking(player);
                    mountedFirstPersonFreeLookWasActive = true;
                }
                return;
            }

            if (mountedFirstPersonFreeLookWasActive) {
                finishMountedFirstPersonFreeLook(player);
                return;
            }

            if (isMountedCombatInputActive(minecraft)) {
                AimRotation aim = readMountedOrbitAim(player);
                if (aim != null) {
                    extendMountedCombatState(player, MOUNTED_ACTION_RELEASE_GRACE_TICKS, aim);
                }
                return;
            }

            // Allow the short release window to expire naturally; the model follows the horse.
            updateMountedCombatState(player);
            return;
        }

        if (mountedFirstPersonFreeLookWasActive) {
            finishMountedFirstPersonFreeLook(player);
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

    private static void finishMountedFirstPersonFreeLook(Entity rider) {
        MountedCombatState state = mountedCombatState;
        if (state != null && rider == Minecraft.getInstance().player) {
            // Free Look has completed its return, or the rider dismounted mid-look.
            // In either case, discard the temporary camera yaw and restore the saved
            // horse heading so the subsequent Free Look return has a stable base angle.
            float restoreYaw = state.vehicle().getYRot();
            float restorePitch = state.vehicle().getXRot();
            applyRotation(rider, restoreYaw, restorePitch);
            sendRotationPacket(Minecraft.getInstance(), rider, restoreYaw, restorePitch);
        }

        if (rider instanceof Player player) {
            MountedHorseCombatState.clear(player);
        }
        mountedCombatState = null;
        mountedFirstPersonFreeLookWasActive = false;
        mountedFirstPersonFreeLookWasLooking = false;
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
            if (isMountedFirstPersonFreeLookActive(player)) {
                // Movement packets must keep the actual horse heading. Camera aim is applied
                // only to the discrete attack/use packet by beginMountedActionPacketRotation().
                Entity vehicle = player.getVehicle();
                if (vehicle != null) {
                    SwivelServerboundMovementPacketAccessor accessor =
                            (SwivelServerboundMovementPacketAccessor) (Object) packet;
                    accessor.modcompat$setYRot(vehicle.getYRot());
                    accessor.modcompat$setXRot(vehicle.getXRot());
                }
                return;
            }

            if (isMountedCombatInputActive(minecraft)) {
                beginMountedCombatAction(player);
            }
            if (!isMountedCombatActive(player)) {
                return;
            }

            MountedCombatState state = mountedCombatState;
            float yaw = state != null && state.vehicle() == player.getVehicle()
                    ? state.vehicleYaw() : player.getVehicle().getYRot();
            float pitch = state != null && state.vehicle() == player.getVehicle()
                    ? state.vehiclePitch() : player.getVehicle().getXRot();
            SwivelServerboundMovementPacketAccessor accessor =
                    (SwivelServerboundMovementPacketAccessor) (Object) packet;
            accessor.modcompat$setYRot(yaw);
            accessor.modcompat$setXRot(pitch);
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

    /** True when a mounted rider is using Swivel's active third-person Orbit Camera. */
    public static boolean isMountedThirdPersonOrbitCameraActive(Entity entity) {
        return isMountedOnHorse(entity) && isOrbitThirdPersonActive(entity);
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
        if (!isMountedCombatActive(rider) && isMountedCombatInputActive(minecraft)) {
            beginMountedCombatAction(rider);
        }
        if (!isMountedCombatActive(rider)) {
            return;
        }

        MountedCombatState state = mountedCombatState;
        if (state == null || state.vehicle() != rider.getVehicle()) {
            return;
        }

        AimRotation liveAim = readMountedOrbitAim(rider);
        float actionYaw = liveAim != null ? liveAim.yaw() : state.aimYaw();
        float actionPitch = liveAim != null ? liveAim.pitch() : state.aimPitch();
        MountedActionPacketRotation packetRotation = new MountedActionPacketRotation(
                state.vehicle(),
                state.vehicleYaw(),
                state.vehiclePitch(),
                actionYaw,
                actionPitch
        );
        MOUNTED_ACTION_PACKET_ROTATION.set(packetRotation);
        sendMountedActionRotation(packetRotation.aimYaw(), packetRotation.aimPitch());
    }

    /** Completes the packet sandwich by restoring the horse's steering angle. */
    public static void endMountedActionPacketRotation() {
        MountedActionPacketRotation packetRotation = MOUNTED_ACTION_PACKET_ROTATION.get();
        if (packetRotation == null) {
            return;
        }

        MOUNTED_ACTION_PACKET_ROTATION.remove();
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
                || !isMountedAimCameraActive(rider)) {
            return;
        }

        float aimYaw = aim.yaw();
        float aimPitch = aim.pitch();
        if (rider instanceof Player player) {
            MountedHorseCombatState.begin(player, graceTicks, aimYaw, aimPitch);
        }

        Entity vehicle = rider.getVehicle();
        MountedCombatState current = mountedCombatState;
        if (current == null || current.vehicle() != vehicle
                || rider.tickCount > current.expiryTick()) {
            mountedCombatState = new MountedCombatState(
                    vehicle,
                    vehicle.getYRot(),
                    vehicle.getXRot(),
                    aimYaw,
                    aimPitch,
                    rider.tickCount + graceTicks
            );
            MountedCombatStatePayload.sendIfSupported();
            return;
        }

        mountedCombatState = new MountedCombatState(
                current.vehicle(),
                current.vehicleYaw(),
                current.vehiclePitch(),
                aimYaw,
                aimPitch,
                Math.max(current.expiryTick(), rider.tickCount + graceTicks)
        );

        // The server must also hold the mount heading: it may tick between the aim and
        // restore rotation packets sent around the actual attack/use action.
        MountedCombatStatePayload.sendIfSupported();
    }

    /**
     * Resolves the mounted action from real client state. This covers vanilla entity swings,
     * held bows/crossbows/tridents, Spell Engine hotbar casts, and RPG Series skill attacks.
     */
    private static boolean isMountedCombatInputActive(Minecraft minecraft) {
        Entity player = minecraft.player;
        if (player == null || minecraft.screen != null || !isMountedOnHorse(player)) {
            return false;
        }

        // Mounted first-person Free Look is a continuous aiming mode, not just camera panning.
        // Keep the rider/horse split active while the key is held and throughout its smooth return.
        if (isMountedFirstPersonFreeLookActive(player)) {
            return true;
        }

        return isOrbitThirdPersonActive(player)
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
                || !isMountedOnHorse(rider)) {
            mountedCombatState = null;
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
            return false;
        }

        if (rider.tickCount > current.expiryTick()) {
            mountedCombatState = null;
            restoreMountedRiderPose(rider, current);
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
    }

    /**
     * Blocks direct Swivel yaw writes to the local horse while an action is active. The captured
     * vehicle yaw is also returned from getRiddenRotation, covering vanilla's normal rider steering
     * path. Both hooks are needed because mods can write the mount rotation through either route.
     */
    public static boolean shouldPreserveMountedVehicleYaw(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity rider = minecraft.player;
        if (entity == null || rider == null || rider.getVehicle() != entity
                || !(entity instanceof AbstractHorse)
                || !ModList.get().isLoaded("swivel")) {
            return false;
        }

        if (rider == minecraft.player && isMountedCombatInputActive(minecraft)) {
            // Snapshot before Swivel's attempted horse rotation is allowed to overwrite it.
            beginMountedCombatAction(rider);
        }
        return updateMountedCombatState(rider);
    }

    /** Rotation supplied to vanilla while the rider is in independent combat-aim mode. */
    public static Vec2 mountedHorseRiddenRotation(Entity vehicle, Entity rider) {
        if (!updateMountedCombatState(rider)) {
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

    /**
     * Better Combat spawns its weapon trails a tick after the attack and normally reads the
     * rider's entity rotation. While mounted Free Look is active that rotation deliberately
     * stays aligned with the horse, so use the rendered Orbit camera only for the local rider's
     * trail particles. Other players and non-mounted attacks keep their original rotation.
     */
    public static float betterCombatMountedTrailYaw(Entity player, float originalYaw) {
        if (player == null || player != Minecraft.getInstance().player || !isMountedOnHorse(player)) {
            return originalYaw;
        }
        float[] aim = mountedOrbitAttackAngles();
        return aim == null ? originalYaw : aim[1];
    }

    public static float betterCombatMountedTrailPitch(Entity player, float originalPitch) {
        if (player == null || player != Minecraft.getInstance().player || !isMountedOnHorse(player)) {
            return originalPitch;
        }
        float[] aim = mountedOrbitAttackAngles();
        return aim == null ? originalPitch : aim[0];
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
     * Reads the rendered camera direction for first-person free look or an actually active
     * third-person Orbit Camera. A normal third-person front view, or a disabled Orbit Camera,
     * must not be mistaken for Swivel aim: its camera faces back toward the player.
     *
     * The player's entity yaw intentionally remains independent from the camera while Orbit
     * is active. The active-state check uses Swivel's public API rather than private fields.
     */
    private static AimRotation readOrbitAim(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == null || entity != minecraft.player
                || !ModList.get().isLoaded("swivel")) {
            return null;
        }

        if (!minecraft.options.getCameraType().isFirstPerson()
                && !isOrbitThirdPersonActive(entity)) {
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
        return isMountedAimCameraActive(entity) ? readOrbitAim(entity) : null;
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

                // Swivel 1.3.0 exposes FreeLook separately from Orbit active().
                // Keep it optional so the existing Orbit integration still works with
                // Swivel versions that do not provide the FreeLook API.
                try {
                    freeLookMethod = runtime.getMethod("freeLook");
                    Class<?> freeLookType = freeLookMethod.getReturnType();
                    freeLookActiveMethod = freeLookType.getMethod("active");
                    freeLookLookingMethod = freeLookType.getMethod("looking");
                } catch (ReflectiveOperationException ignored) {
                    freeLookMethod = null;
                    freeLookActiveMethod = null;
                    freeLookLookingMethod = null;
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Swivel is optional and may not expose this API in every version.
            } finally {
                lookupComplete = true;
            }
        }
    }
}
