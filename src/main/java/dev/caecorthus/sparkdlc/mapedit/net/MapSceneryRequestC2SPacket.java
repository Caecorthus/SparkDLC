package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: extract the source sections of one configured scenery clip of the world the player
 * stands in. {@code worldId} pins the physical runtime copy the client believes it occupies (a stale
 * request of a recycled world answers nothing), {@code revision} the environment revision the client's
 * clip list came from — the server answers only while its own revision still matches, so sections of an
 * outdated layout never mix into a refreshed mesh — and {@code clipId} one clip of the configuration.
 * {@code requestId} is the per-clip refresh generation the client owns: a new request of the same clip
 * replaces the one in flight, the sections answer with the id echoed, and the client drops everything
 * that is not its newest generation. The server re-reads the live source blocks for every generation —
 * block edits of the material never change the configuration revision, so nothing here is served from a
 * permanent cache. / 客户端到服务端：提取玩家所处世界中一个已配置外景片段的源 section。{@code worldId}
 * 钉住客户端认为自己占据的物理运行副本（回收世界的过期请求得不到应答），{@code revision} 是客户端片段
 * 列表来源的环境修订——服务端只在自身修订仍匹配时应答，过期布局的 section 绝不混入刷新中的网格。
 * {@code clipId} 是配置中的一个片段。{@code requestId} 是客户端自有的按片段刷新代次：同一片段的新请求
 * 替代在途旧请求，section 原样回显该 id，客户端丢弃一切非最新代次的数据。服务端为每个代次真正重读
 * 活动源方块——素材的方块编辑绝不改变配置修订，因此这里没有永久缓存成品。
 */
public record MapSceneryRequestC2SPacket(
        Identifier worldId,
        long revision,
        String clipId,
        long requestId
) implements CustomPayload {

    public static final int MAX_CLIP_ID_LENGTH = 64;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_scenery_request");
    public static final Id<MapSceneryRequestC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapSceneryRequestC2SPacket> CODEC =
            PacketCodec.of(MapSceneryRequestC2SPacket::write, MapSceneryRequestC2SPacket::read);

    /** Convenience form of the first-generation request. / 首代请求的便捷形态。 */
    public MapSceneryRequestC2SPacket(Identifier worldId, long revision, String clipId) {
        this(worldId, revision, clipId, 0L);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(worldId);
        buf.writeLong(revision);
        buf.writeString(clipId, MAX_CLIP_ID_LENGTH);
        buf.writeLong(requestId);
    }

    private static MapSceneryRequestC2SPacket read(PacketByteBuf buf) {
        return new MapSceneryRequestC2SPacket(buf.readIdentifier(), buf.readLong(),
                buf.readString(MAX_CLIP_ID_LENGTH), buf.readLong());
    }
}
