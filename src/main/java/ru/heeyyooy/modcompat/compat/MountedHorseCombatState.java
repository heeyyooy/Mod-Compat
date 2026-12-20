package ru.heeyyooy.modcompat.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the horse's steering heading separate from the rider's temporary Orbit attack pose.
 * The client refreshes the steering angles while WASD is held; both logical sides consume those
 * angles in AbstractHorse.getRiddenRotation instead of reading the temporary rider aim.
 */
public final class MountedHorseCombatState {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int DISCRETE_ACTION_GRACE_TICKS = 8;
    private static final Map<StateKey, State> STATES = new HashMap<>();
    private static int lastControlLogTick = Integer.MIN_VALUE;

    private record StateKey(UUID playerId, boolean clientSide) {
    }

    private record State(
            UUID horseId,
            float horseYaw,
            float horsePitch,
            boolean headingLocked,
            float aimYaw,
            float aimPitch,
            int expiryTick
    ) {
    }

    private MountedHorseCombatState() {
    }

    /** Starts or extends an action, using the current rider pose and live horse heading. */
    public static void begin(Player rider, int graceTicks) {
        if (rider == null || !(rider.getVehicle() instanceof AbstractHorse horse)) {
            return;
        }
        begin(
                rider,
                graceTicks,
                rider.getYRot(),
                rider.getXRot(),
                horse.getYRot(),
                horse.getXRot()
        );
    }

    /** Starts or refreshes the independent pose using the current Orbit aim and live horse heading. */
    public static void begin(Player rider, int graceTicks, float aimYaw, float aimPitch) {
        if (rider == null || !(rider.getVehicle() instanceof AbstractHorse horse)) {
            return;
        }
        begin(
                rider,
                graceTicks,
                aimYaw,
                aimPitch,
                horse.getYRot(),
                horse.getXRot()
        );
    }

    /**
     * Updates the active horse heading from the client's separately captured steering rotation.
     * This is intentionally sent as data: the server cannot infer WASD steering from the
     * temporary attack rotation packet.
     */
    public static void begin(
            Player rider,
            int graceTicks,
            float aimYaw,
            float aimPitch,
            float steeringYaw,
            float steeringPitch
    ) {
        if (rider == null || graceTicks <= 0
                || !(rider.getVehicle() instanceof AbstractHorse horse)
                || !Float.isFinite(aimYaw) || !Float.isFinite(aimPitch)
                || !Float.isFinite(steeringYaw) || !Float.isFinite(steeringPitch)) {
            return;
        }

        StateKey key = key(rider);
        int expiry = rider.tickCount + Math.max(graceTicks, DISCRETE_ACTION_GRACE_TICKS);
        synchronized (STATES) {
            STATES.put(key, new State(
                    horse.getUUID(),
                    steeringYaw,
                    steeringPitch,
                    true,
                    aimYaw,
                    aimPitch,
                    expiry
            ));
        }
    }

    /**
     * Rotation returned to AbstractHorse.tickControlled. The server and client use the
     * separately supplied steering angles, never the rider's temporary combat aim.
     */
    public static Vec2 controlledRotation(AbstractHorse horse, Player rider) {
        State state = getActiveState(horse, rider);
        if (state == null || !state.headingLocked()) {
            return null;
        }
        if (lastControlLogTick == Integer.MIN_VALUE
                || rider.tickCount < lastControlLogTick
                || rider.tickCount - lastControlLogTick >= 4) {
            lastControlLogTick = rider.tickCount;
            LOGGER.info(
                    "[Mod Compat][Horse Steering] stage=GET_RIDDEN_ROTATION_OVERRIDE side={} tick={} "
                            + "riderYaw={} liveHorseYaw={} returnedPitchYaw=({}, {}) "
                            + "savedHorseYaw={} savedHorsePitch={} aimYaw={} aimPitch={} expiryTick={} "
                            + "reason=use_separate_client_steering_rotation",
                    rider.level().isClientSide ? "client" : "server",
                    rider.tickCount,
                    rider.getYRot(),
                    horse.getYRot(),
                    state.horsePitch(), state.horseYaw(),
                    state.horseYaw(), state.horsePitch(),
                    state.aimYaw(), state.aimPitch(),
                    state.expiryTick()
            );
        }
        return new Vec2(state.horsePitch(), state.horseYaw());
    }

    /**
     * Releases only the horse-heading override while preserving the aim/animation grace state.
     * The saved heading is refreshed from the live horse so the next action starts from reality.
     */
    public static void releaseHeadingLock(Player rider) {
        if (rider == null || !(rider.getVehicle() instanceof AbstractHorse horse)) {
            return;
        }

        StateKey key = key(rider);
        synchronized (STATES) {
            State current = STATES.get(key);
            if (current == null || !current.horseId().equals(horse.getUUID())
                    || rider.tickCount > current.expiryTick()) {
                return;
            }

            STATES.put(key, new State(
                    current.horseId(),
                    horse.getYRot(),
                    horse.getXRot(),
                    false,
                    current.aimYaw(),
                    current.aimPitch(),
                    current.expiryTick()
            ));
        }
    }

    /** Returns temporary (pitch, yaw) for the rider model, or null outside combat. */
    public static Vec2 aimRotation(AbstractHorse horse, Player rider) {
        State state = getActiveState(horse, rider);
        if (state == null) {
            return null;
        }
        return new Vec2(state.aimPitch(), state.aimYaw());
    }

    /** True while AbstractHorse.positionRider should preserve the rider's independent pose. */
    public static boolean isActive(Entity vehicle, Entity passenger) {
        if (!(vehicle instanceof AbstractHorse horse)
                || !(passenger instanceof Player rider)) {
            return false;
        }
        return getActiveState(horse, rider) != null;
    }

    private static State getActiveState(AbstractHorse horse, Player rider) {
        if (horse == null || rider == null || rider.getVehicle() != horse) {
            return null;
        }

        StateKey key = key(rider);
        synchronized (STATES) {
            State state = STATES.get(key);
            if (state == null || !state.horseId().equals(horse.getUUID())) {
                if (state != null) {
                    STATES.remove(key);
                }
                return null;
            }

            if (rider.tickCount > state.expiryTick()) {
                STATES.remove(key);
                restoreRiderPose(rider, horse, state);
                return null;
            }
            return state;
        }
    }

    public static void clear(Player rider) {
        if (rider == null) {
            return;
        }
        synchronized (STATES) {
            STATES.remove(key(rider));
        }
    }

    private static StateKey key(Player rider) {
        return new StateKey(rider.getUUID(), rider.level().isClientSide);
    }

    private static void restoreRiderPose(Player rider, AbstractHorse horse, State state) {
        float yaw = horse.getYRot();
        rider.setYRot(yaw);
        rider.yRotO = yaw;
        if (rider instanceof LivingEntity living) {
            living.setYHeadRot(yaw);
            living.setYBodyRot(yaw);
        }
    }
}
