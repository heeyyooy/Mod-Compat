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
 * Synchronizes the horse's independent steering heading while the rider aims with Orbit Camera.
 * This is a separate payload so the existing mounted-combat payload remains wire-compatible.
 */
public record MountedHorseHeadingPayload(float horseYaw, float horsePitch) implements CustomPacketPayload {
    public static final Type<MountedHorseHeadingPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ModCompat.MOD_ID, "mounted_horse_heading"));
    public static final StreamCodec<ByteBuf, MountedHorseHeadingPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT, MountedHorseHeadingPayload::horseYaw,
                    ByteBufCodecs.FLOAT, MountedHorseHeadingPayload::horsePitch,
                    MountedHorseHeadingPayload::new
            );

    private static float lastSentHorseYaw = Float.NaN;
    private static float lastSentHorsePitch = Float.NaN;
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
                    MountedHorseCombatState.synchronizeFromClient(
                            context.player(),
                            payload.horseYaw(),
                            payload.horsePitch(),
                            8
                    );
                });
    }

    /** Sends only when the independent horse heading changes. */
    public static void sendIfSupported(float horseYaw, float horsePitch) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        var connection = minecraft.getConnection();
        if (player == null || connection == null || !connection.hasChannel(TYPE)
                || !Float.isFinite(horseYaw) || !Float.isFinite(horsePitch)) {
            return;
        }

        if (player != lastSentPlayer || connection != lastSentConnection) {
            lastSentPlayer = player;
            lastSentConnection = connection;
            lastSentHorseYaw = Float.NaN;
            lastSentHorsePitch = Float.NaN;
        }

        if (Float.compare(horseYaw, lastSentHorseYaw) == 0
                && Float.compare(horsePitch, lastSentHorsePitch) == 0) {
            return;
        }

        lastSentHorseYaw = horseYaw;
        lastSentHorsePitch = horsePitch;
        PacketDistributor.sendToServer(new MountedHorseHeadingPayload(horseYaw, horsePitch));
    }
}
