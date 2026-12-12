package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the personal observation state of one editor. {@code inspecting} is true while the
 * operator stands at a clip's source material — the client pauses their personal loop presentation so
 * the real blocks and the selection box are what they see — and false once they return to the
 * observation pose, where the loop preview resumes. The state is personal: other editors of the same
 * copy keep their own presentation, and it never touches the world simulation or any round state.
 * {@code worldId} keys the physical copy the state belongs to. / 服务端到客户端：一名编辑者的个人
 * 观察状态。{@code inspecting} 在操作者身处片段素材旁时为真——客户端暂停其个人循环呈现，使真实方块
 * 与选框成为其所见——返回观察姿态后为 false，循环预览恢复。状态是个人级的：同一副本的其他编辑者
 * 保留各自呈现，且它绝不触碰世界模拟或任何对局状态。{@code worldId} 键控状态所属的物理副本。
 */
public record MapSceneryViewS2CPacket(
        Identifier worldId,
        boolean inspecting
) implements CustomPayload {

    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_scenery_view");
    public static final Id<MapSceneryViewS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapSceneryViewS2CPacket> CODEC =
            PacketCodec.of(MapSceneryViewS2CPacket::write, MapSceneryViewS2CPacket::read);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(worldId);
        buf.writeBoolean(inspecting);
    }

    private static MapSceneryViewS2CPacket read(PacketByteBuf buf) {
        return new MapSceneryViewS2CPacket(buf.readIdentifier(), buf.readBoolean());
    }
}
