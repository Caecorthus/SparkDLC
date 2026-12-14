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
    /**
     * Targets per snapshot, and the bound of a target's task ordinal: Wathe's four tasks plus the appended
     * StarRailExpress ones (twelve) fit, with room in the one-int duplicate mask. / 每份快照的目标数上限，也是目标任务
     * 序号的上界：Wathe 的四种任务加追加的残月任务（共十二种）都放得下，且不超出一个 int 的去重掩码。
     */
    public static final int MAX_TARGETS = 16;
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

    /**
     * One nearest reachable point per unfinished task ({@code task} is the task's ordinal, {@code distance} its
     * walkable route length in whole metres); only the primary point carries a particle route.
     * 每个未完成任务一个最近的可达任务点（{@code task} 为任务序号，{@code distance} 为可行走路线长度，取整米）；只有主目标
     * 带有粒子路线。
     */
    public record Target(int task, BlockPos goal, float distance) {
        public Target {
            goal = Objects.requireNonNull(goal, "goal").toImmutable();
            if (task < 0 || task >= MAX_TARGETS || !Float.isFinite(distance) || distance < 0) {
                throw new IllegalArgumentException("Invalid navigation target");
            }
        }
    }

    /**
     * The owner's whole navigation state. {@code pathKept} says the route window is the one of the previous snapshot
     * and is not repeated: {@code path} is then empty and the client keeps the path and distance it holds, so a
     * change of the targets or of the status alone never re-sends up to {@link #MAX_PATH_POINTS} points.
     * 本人的完整导航状态。{@code pathKept} 表示路线窗口与上一份快照相同、不再重复下发：此时 {@code path} 为空，客户端保留
     * 手中的路线与距离，因此仅目标或状态变化时绝不会重发最多 {@link #MAX_PATH_POINTS} 个路径点。
     */
    public record Snapshot(Identifier world, long round, int request, int sequence, boolean enabled, NavigationStatus status,
                           int task, BlockPos goal, float distance, List<Vec3d> path, boolean pathKept,
                           List<Target> targets) implements CustomPayload {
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
            if (round < 1 || task < -1 || task >= MAX_TARGETS || path.size() > MAX_PATH_POINTS || !Float.isFinite(distance) || distance < 0
                    || pathKept && !path.isEmpty()) {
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
            buf.writeBoolean(pathKept);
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
            boolean pathKept = buf.readBoolean();
            int targetCount = buf.readVarInt();
            if (targetCount < 0 || targetCount > MAX_TARGETS) throw new IllegalArgumentException("Too many navigation targets");
            List<Target> targets = new ArrayList<>(targetCount);
            for (int i = 0; i < targetCount; i++) targets.add(new Target(buf.readByte(), buf.readBlockPos(), buf.readFloat()));
            return new Snapshot(world, round, request, sequence, enabled, NavigationStatus.values()[state], task, goal, distance, path,
                    pathKept, targets);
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
