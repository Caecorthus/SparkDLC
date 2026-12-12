package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * The owner's one scene-task glow target, server to client, owner only. {@code sequence} orders the owner's updates
 * inside one connection; {@code present == false} is a clear (off, paused, task finished, no reachable point).
 * The target kind travels as a stable string ({@code transport_start}, {@code transport_end}, {@code pray},
 * {@code minigame:<type>}) rather than an ordinal, so adding kinds never shifts old meanings. The packet answers
 * nothing the client sends — there is no C2S counterpart — and the server is the only adjudicator of which target
 * exists; the client never picks one itself.
 * 本人唯一的场景任务 glow 目标，服务端到客户端、仅本人。{@code sequence} 在一次连接内为拥有者的更新排序；
 * {@code present == false} 表示清除（关闭、暂停、任务完成、没有可达点）。目标类型以稳定字符串
 * （{@code transport_start}、{@code transport_end}、{@code pray}、{@code minigame:<type>}）传输而非序号，
 * 新增类型不会移动旧含义。该包不回应客户端发送的任何内容——没有 C2S 对应包——目标是哪一个只由服务端裁决；
 * 客户端绝不自行挑选。
 */
public record MapTaskGuidanceS2CPacket(Identifier world, int sequence, boolean present, String kind, BlockPos pos)
        implements CustomPayload {
    public static final int MAX_KIND_LENGTH = 64;
    public static final Id<MapTaskGuidanceS2CPacket> ID = new Id<>(SparkDLC.id("map_task_guidance"));
    public static final PacketCodec<RegistryByteBuf, MapTaskGuidanceS2CPacket> CODEC = PacketCodec.of(
            (value, buf) -> {
                buf.writeIdentifier(value.world());
                buf.writeVarInt(value.sequence());
                buf.writeBoolean(value.present());
                buf.writeString(value.kind(), MAX_KIND_LENGTH);
                buf.writeBlockPos(value.pos());
            },
            buf -> new MapTaskGuidanceS2CPacket(buf.readIdentifier(), buf.readVarInt(), buf.readBoolean(),
                    buf.readString(MAX_KIND_LENGTH), buf.readBlockPos()));

    public MapTaskGuidanceS2CPacket {
        java.util.Objects.requireNonNull(world, "world");
        java.util.Objects.requireNonNull(kind, "kind");
        pos = java.util.Objects.requireNonNull(pos, "pos").toImmutable();
        if (kind.length() > MAX_KIND_LENGTH || present && kind.isEmpty()
                || !present && (!kind.isEmpty() || !BlockPos.ORIGIN.equals(pos))) {
            throw new IllegalArgumentException("Invalid task guidance target");
        }
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
