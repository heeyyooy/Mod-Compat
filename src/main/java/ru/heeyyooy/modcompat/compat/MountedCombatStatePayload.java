package ru.heeyyooy.modcompat.compat;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.heeyyooy.modcompat.ModCompat;

/**
 * Keeps the logical server's horse-heading lock alive while the local rider is aiming.
 * The payload carries no client-supplied angles; the server snapshots its own horse rotation.
 */
public record MountedCombatStatePayload() implements CustomPacketPayload {
    public static final Type<MountedCombatStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ModCompat.MOD_ID, "mounted_combat_state"));
    private static final MountedCombatStatePayload INSTANCE = new MountedCombatStatePayload();
    public static final StreamCodec<ByteBuf, MountedCombatStatePayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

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
                    MountedHorseCombatState.begin(rider, 8);
                });
        MountedCombatReleasePayload.register(event);
    }

    /** Sends at most once per client tick, and only if the remote server registered this channel. */
    public static void sendIfSupported() {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        var connection = minecraft.getConnection();
        if (player == null || connection == null || !connection.hasChannel(TYPE)) {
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
        PacketDistributor.sendToServer(INSTANCE);
    }
}
