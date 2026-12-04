package dev.caecorthus.sparkdlc.navigation;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Explicit owner toggle and bounded private routes. Clients supply no destination or player identity. */
public final class TaskNavigationPackets {
    public static final int MAX_PATH_POINTS = 4096;
    private static boolean registered;

    private TaskNavigationPackets() {}

    public record Toggle(boolean enabled, long round, int request) implements CustomPayload {
        public static final Id<Toggle> ID = new Id<>(SparkDLC.id("task_navigation_toggle"));
        public static final PacketCodec<RegistryByteBuf, Toggle> CODEC = PacketCodec.of(Toggle::write, Toggle::read);

        private void write(PacketByteBuf buf) {
            buf.writeBoolean(enabled);
            buf.writeVarLong(round);
            buf.writeVarInt(request);
        }

        private static Toggle read(PacketByteBuf buf) {
            return new Toggle(buf.readBoolean(), buf.readVarLong(), buf.readVarInt());
        }

        @Override
        public Id<Toggle> getId() { return ID; }
    }

    public record Snapshot(Identifier world, long round, int request, int sequence, boolean enabled, NavigationStatus status,
                           int task, BlockPos goal, float distance, List<Vec3d> path) implements CustomPayload {
        public static final Id<Snapshot> ID = new Id<>(SparkDLC.id("task_navigation"));
        public static final PacketCodec<RegistryByteBuf, Snapshot> CODEC = PacketCodec.of(Snapshot::write, Snapshot::read);

        public Snapshot {
            Objects.requireNonNull(world, "world");
            Objects.requireNonNull(status, "status");
            goal = Objects.requireNonNull(goal, "goal").toImmutable();
            path = List.copyOf(path);
            if (round < 1 || task < -1 || task > 3 || path.size() > MAX_PATH_POINTS || !Float.isFinite(distance) || distance < 0) {
                throw new IllegalArgumentException("Invalid navigation snapshot");
            }
            for (Vec3d point : path) {
                if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z)) {
                    throw new IllegalArgumentException("Invalid navigation point");
                }
            }
        }

        private void write(PacketByteBuf buf) {
            buf.writeIdentifier(world);
            buf.writeVarLong(round);
            buf.writeVarInt(request);
            buf.writeVarInt(sequence);
            buf.writeBoolean(enabled);
            buf.writeByte(status.ordinal());
            buf.writeByte(task);
            buf.writeBlockPos(goal);
            buf.writeFloat(distance);
            buf.writeVarInt(path.size());
            for (Vec3d point : path) {
                buf.writeDouble(point.x);
                buf.writeDouble(point.y);
                buf.writeDouble(point.z);
            }
        }

        private static Snapshot read(PacketByteBuf buf) {
            Identifier world = buf.readIdentifier();
            long round = buf.readVarLong();
            int request = buf.readVarInt();
            int sequence = buf.readVarInt();
            boolean enabled = buf.readBoolean();
            int state = buf.readUnsignedByte();
            if (state >= NavigationStatus.values().length) throw new IllegalArgumentException("Invalid navigation state");
            int task = buf.readByte();
            BlockPos goal = buf.readBlockPos();
            float distance = buf.readFloat();
            int count = buf.readVarInt();
            if (count < 0 || count > MAX_PATH_POINTS) throw new IllegalArgumentException("Navigation path is too large");
            List<Vec3d> path = new ArrayList<>(count);
            for (int i = 0; i < count; i++) path.add(new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()));
            return new Snapshot(world, round, request, sequence, enabled, NavigationStatus.values()[state], task, goal, distance, path);
        }

        @Override
        public Id<Snapshot> getId() { return ID; }
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playC2S().register(Toggle.ID, Toggle.CODEC);
        PayloadTypeRegistry.playS2C().register(Snapshot.ID, Snapshot.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Toggle.ID,
                (toggle, context) -> TaskNavigationService.setEnabled(context.player(), toggle));
    }
}
