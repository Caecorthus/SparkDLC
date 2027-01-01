package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the bounded environment snapshot of the one runtime world it is sent for.
 * {@code worldId} is the physical runtime key of the world (clients key their cache by it, so a stale
 * packet of a recycled world can never leak into a new one), {@code revision} a per-instance
 * monotonically increasing counter of the environment state — a later packet of the same world always
 * wins — and {@code configuration} the root-shaped snapshot
 * {@code MapEditEnvironment.snapshot(...)} produces plus the match's optional fall sound rule. Only bounded
 * leaves travel, never rooms, variables or unknown keys. An empty configuration clears the world's environment state; it is what
 * players receive when they stand in a world without a map environment at all. {@code editor} marks a
 * shared editing copy: the client-side preview semantics attach to it, while a match copy renders its
 * published environment without any editor affordances. The payload is server-driven state sync only;
 * it never asks the client to change game state.
 * 服务端到客户端：所发往的那个运行副本世界的有界环境快照。{@code worldId} 是世界的物理运行键（客户端
 * 以此作为缓存键，回收世界的过期包绝不泄入新世界），{@code revision} 是按实例单调递增的环境状态计数——
 * 同一世界的新包总是胜出——{@code configuration} 是 {@code MapEditEnvironment.snapshot(...)} 产生的
 * 根形状快照，加上比赛副本可选的摔伤音效规则。只有有界字段，绝无房间、变量或未知键。空 configuration 清除该世界的环境状态；玩家
 * 身处没有地图环境的世界时收到的正是它。{@code editor} 标记共享编辑副本：客户端预览语义依附其上，而
 * 比赛副本按发布的环境渲染、不带任何编辑器功能。本负载仅为服务端驱动的状态同步；它从不要求客户端
 * 改变游戏状态。
 */
public record MapEnvironmentS2CPayload(
        Identifier worldId,
        long revision,
        NbtCompound configuration,
        boolean editor
) implements CustomPayload {

    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_environment");
    public static final Id<MapEnvironmentS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEnvironmentS2CPayload> CODEC =
            PacketCodec.of(MapEnvironmentS2CPayload::write, MapEnvironmentS2CPayload::read);

    public MapEnvironmentS2CPayload {
        configuration = configuration.copy();
    }

    /** The clearing form of the payload: no environment state survives for this world. / 负载的清除形态：该世界不保留任何环境状态。 */
    public static MapEnvironmentS2CPayload clearing(Identifier worldId, long revision) {
        return new MapEnvironmentS2CPayload(worldId, revision, new NbtCompound(), false);
    }

    /** True while the snapshot carries no environment state at all. / 快照不携带任何环境状态时为真。 */
    public boolean empty() {
        return !configuration.contains("MapConfiguration", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(worldId);
        buf.writeLong(revision);
        MapEditNbtCodec.writeNbt(buf, configuration);
        buf.writeBoolean(editor);
    }

    private static MapEnvironmentS2CPayload read(PacketByteBuf buf) {
        return new MapEnvironmentS2CPayload(buf.readIdentifier(), buf.readLong(),
                MapEditNbtCodec.readNbt(buf), buf.readBoolean());
    }
}
