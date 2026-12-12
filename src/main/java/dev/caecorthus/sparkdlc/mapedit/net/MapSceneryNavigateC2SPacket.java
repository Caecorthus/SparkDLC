package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: a scenery editing navigation request. {@code action} is {@link #SOURCE} — teleport
 * next to the clip's source box so the operator sees the real blocks and frames the selection,
 * remembering the pose they came from; {@link #CENTER} — teleport next to the configured display
 * center; or {@link #RETURN} — teleport back to the remembered pose. {@code mapId} and {@code revision}
 * pin the editing session and the configuration generation the client built its request from: a stale
 * revision answers nothing, exactly like the point navigation of the workspace. {@code clipId} is
 * required for {@link #SOURCE} and ignored otherwise. The server computes the actual destination from
 * the authoritative draft — the packet never carries coordinates, so a crafted one cannot teleport the
 * operator anywhere the configuration does not imply. / 客户端到服务端：外景编辑导航请求。
 * {@code action} 为 {@link #SOURCE}——传送到片段源盒旁，让操作者看到真实方块并框选选区，同时记住其
 * 来处姿态；{@link #CENTER}——传送到配置的播放中心旁；或 {@link #RETURN}——传送回记忆的姿态。
 * {@code mapId} 与 {@code revision} 钉住编辑会话和客户端构建请求所依据的配置代次：过期修订不应答，
 * 与工作台点位导航完全一致。{@code clipId} 为 {@link #SOURCE} 所需，其余忽略。服务端从权威草稿
 * 计算实际目的地——数据包绝不携带坐标，因此伪造的包无法把操作者传送到配置未蕴含的任何地方。
 */
public record MapSceneryNavigateC2SPacket(
        Identifier mapId,
        long revision,
        int action,
        String clipId
) implements CustomPayload {

    public static final int SOURCE = 0;
    public static final int CENTER = 1;
    public static final int RETURN = 2;

    public static final int MAX_CLIP_ID_LENGTH = 64;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_scenery_navigate");
    public static final Id<MapSceneryNavigateC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapSceneryNavigateC2SPacket> CODEC =
            PacketCodec.of(MapSceneryNavigateC2SPacket::write, MapSceneryNavigateC2SPacket::read);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(mapId);
        buf.writeLong(revision);
        buf.writeVarInt(action);
        buf.writeString(clipId == null ? "" : clipId, MAX_CLIP_ID_LENGTH);
    }

    private static MapSceneryNavigateC2SPacket read(PacketByteBuf buf) {
        return new MapSceneryNavigateC2SPacket(buf.readIdentifier(), buf.readLong(), buf.readVarInt(),
                buf.readString(MAX_CLIP_ID_LENGTH));
    }
}
