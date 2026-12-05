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
    public static final int MAX_TARGETS = 4;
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

    /** One nearest reachable point per unfinished task; only the primary point carries a particle route. */
    public record Target(int task, BlockPos goal, float distance) {
        public Target {
            goal = Objects.requireNonNull(goal, "goal").toImmutable();
            if (task < 0 || task >= MAX_TARGETS || !Float.isFinite(distance) || distance < 0) {
                throw new IllegalArgumentException("Invalid navigation target");
            }
        }
    }

    public record Snapshot(Identifier world, long round, int request, int sequence, boolean enabled, NavigationStatus status,
                           int task, BlockPos goal, float distance, List<Vec3d> path, List<Target> targets) implements CustomPayload {
        public static final Id<Snapshot> ID = new Id<>(SparkDLC.id("task_navigation_v2"));
        public static final PacketCodec<RegistryByteBuf, Snapshot> CODEC = PacketCodec.of(Snapshot::write, Snapshot::read);

        public Snapshot {
            Objects.requireNonNull(world, "world");
            Objects.requireNonNull(status, "status");
            goal = Objects.requireNonNull(goal, "goal").toImmutable();
            path = List.copyOf(path);
            targets = List.copyOf(targets);
            if (targets.size() > MAX_TARGETS) throw new IllegalArgumentException("Too many navigation targets");
            int seen = 0;
            for (Target target : targets) {
                int bit = 1 << target.task();
                if ((seen & bit) != 0) throw new IllegalArgumentException("Duplicate navigation task");
                seen |= bit;
            }
            if (round < 1 || task < -1 || task > 3 || path.size() > MAX_PATH_POINTS || !Float.isFinite(distance) || distance < 0) {
                throw new IllegalArgumentException("Invalid navigation snapshot");
            }
            for (Vec3d point : path) {
                if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z)) {
                    throw new IllegalArgumentException("Invalid navigation point");
                }
            }
        }

        public Snapshot(Identifier world, long round, int request, int sequence, boolean enabled, NavigationStatus status,
                        int task, BlockPos goal, float distance, List<Vec3d> path) {
            this(world, round, request, sequence, enabled, status, task, goal, distance, path,
                    enabled && task >= 0 && status != NavigationStatus.OFF && status != NavigationStatus.PAUSED
                            ? List.of(new Target(task, goal, distance)) : List.of());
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
            buf.writeVarInt(targets.size());
            for (Target target : targets) {
                buf.writeByte(target.task());
                buf.writeBlockPos(target.goal());
                buf.writeFloat(target.distance());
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
            int targetCount = buf.readVarInt();
            if (targetCount < 0 || targetCount > MAX_TARGETS) throw new IllegalArgumentException("Too many navigation targets");
            List<Target> targets = new ArrayList<>(targetCount);
            for (int i = 0; i < targetCount; i++) targets.add(new Target(buf.readByte(), buf.readBlockPos(), buf.readFloat()));
            return new Snapshot(world, round, request, sequence, enabled, NavigationStatus.values()[state], task, goal, distance, path, targets);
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
