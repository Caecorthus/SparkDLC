package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Server to client: one extracted source section of one scenery clip, or the terminal frame of its
 * extraction. {@code section} carries {@code sx/sy/sz} absolute section coordinates, {@code states} the
 * raw block-state registry ids as an int array of 4096 entries in {@code (y << 8) | (z << 4) | x}
 * order — air for everything outside the clip box — {@code block_light}/{@code sky_light} byte arrays
 * of 2048 entries in vanilla {@code ChunkNibbleArray} layout (the even index of the same ordering takes
 * the low nibble of its byte, the odd index the high one — shift {@code (index & 1) * 4}), {@code request_id} echoing the generation
 * of the request being answered, {@code last} marking the final frame of the clip (whose {@code states}
 * may then be absent) and an optional {@code error} string when the extraction refused — the terminal
 * frame always carries either states or an error, never both as success. The payload answers exactly
 * the requesting player and only while they still stand in the world the request named. / 服务端到
 * 客户端：一个外景片段的一个已提取源 section，或其提取的终帧。{@code section} 携带 {@code sx/sy/sz}
 * 绝对 section 坐标、{@code states} 原始方块状态注册 id（4096 项 int 数组，
 * {@code (y << 8) | (z << 4) | x} 顺序——片段盒外一律空气）、{@code block_light}/{@code sky_light}
 * 2048 项 byte 数组（原版 ChunkNibbleArray 布局：同序偶数索引占字节低 nibble、奇数占高 nibble——
 * 位移 {@code (index & 1) * 4}）、
 * 原样回显请求代次的 {@code request_id}、标记片段终帧的 {@code last}（其 {@code states} 可缺）与
 * 提取被拒绝时的可选 {@code error} 字符串——终帧总是携带 states 或 error 之一，两者绝不同时为成功。
 * 负载只应答请求者本人，且仅当其仍身处请求所指的世界。
 */
public record MapScenerySectionS2CPacket(
        Identifier worldId,
        long revision,
        String clipId,
        NbtCompound section
) implements CustomPayload {

    public static final int MAX_CLIP_ID_LENGTH = 64;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_scenery_section");
    public static final Id<MapScenerySectionS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapScenerySectionS2CPacket> CODEC =
            PacketCodec.of(MapScenerySectionS2CPacket::write, MapScenerySectionS2CPacket::read);

    public MapScenerySectionS2CPacket {
        section = section.copy();
    }

    /** The request generation this frame answers, echoed from the C2S request. / 本帧应答的请求代次，回显自 C2S 请求。 */
    public long requestId() {
        return section.getLong("request_id");
    }

    /** True on the terminal frame of the clip's extraction. / 片段提取终帧时为真。 */
    public boolean last() {
        return section.getBoolean("last");
    }

    /** The refusal reason of a failed extraction, or null on success. / 提取失败时的拒绝原因，成功时为 null。 */
    public @Nullable String error() {
        return section.contains("error", net.minecraft.nbt.NbtElement.STRING_TYPE)
                ? section.getString("error") : null;
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(worldId);
        buf.writeLong(revision);
        buf.writeString(clipId, MAX_CLIP_ID_LENGTH);
        MapEditNbtCodec.writeNbt(buf, section);
    }

    private static MapScenerySectionS2CPacket read(PacketByteBuf buf) {
        return new MapScenerySectionS2CPacket(buf.readIdentifier(), buf.readLong(),
                buf.readString(MAX_CLIP_ID_LENGTH), MapEditNbtCodec.readNbt(buf));
    }
}
