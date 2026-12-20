package ru.heeyyooy.modcompat.compat;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.heeyyooy.modcompat.ModCompat;

/**
 * Sends the live Orbit aim separately from the rider's actual horse-steering rotation.
 * The server consumes only the steering angles for horse control while this state is active.
 */
public record MountedCombatStatePayload(
        float aimYaw,
        float aimPitch,
        float steeringYaw,
        float steeringPitch
) implements CustomPacketPayload {
    public static final Type<MountedCombatStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ModCompat.MOD_ID, "mounted_combat_state"));
    public static final StreamCodec<ByteBuf, MountedCombatStatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT, MountedCombatStatePayload::aimYaw,
                    ByteBufCodecs.FLOAT, MountedCombatStatePayload::aimPitch,
                    ByteBufCodecs.FLOAT, MountedCombatStatePayload::steeringYaw,
                    ByteBufCodecs.FLOAT, MountedCombatStatePayload::steeringPitch,
                    MountedCombatStatePayload::new
            );

    private static int lastSentTick = Integer.MIN_VALUE;
    private static Player lastSentPlayer;
    private static Object lastSentConnection;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .optional()
                .playToServer(TYPE, STREAM_CODEC, (payload, context) -> {
                    Player rider = context.player();
                    MountedHorseCombatState.begin(
                            rider,
                            8,
                            payload.aimYaw(),
                            payload.aimPitch(),
                            payload.steeringYaw(),
                            payload.steeringPitch()
                    );
                });
        MountedCombatReleasePayload.register(event);
    }

    /** Sends at most once per client tick, and only if the remote server registered this channel. */
    public static void sendIfSupported(
            float aimYaw, float aimPitch, float steeringYaw, float steeringPitch) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        var connection = minecraft.getConnection();
        if (player == null || connection == null || !connection.hasChannel(TYPE)
                || !Float.isFinite(aimYaw) || !Float.isFinite(aimPitch)
                || !Float.isFinite(steeringYaw) || !Float.isFinite(steeringPitch)) {
            return;
        }

        if (player != lastSentPlayer || connection != lastSentConnection) {
            lastSentPlayer = player;
            lastSentConnection = connection;
            lastSentTick = Integer.MIN_VALUE;
        }

        int tick = player.tickCount;
        if (tick == lastSentTick) {
            return;
        }

        lastSentTick = tick;
        PacketDistributor.sendToServer(
                new MountedCombatStatePayload(aimYaw, aimPitch, steeringYaw, steeringPitch)
        );
    }
}
