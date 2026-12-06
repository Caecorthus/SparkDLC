package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/**
 * Tells the client that the preview gun of a refit is in its selected hotbar slot, so it opens TACZ's refit screen
 * on it. Sent after the inventory and the selected slot, which travel in vanilla packets.
 * 告诉客户端改装用的预览枪已在其选中的快捷栏位中，客户端随即对它打开 TACZ 的改枪界面。在物品栏与选中栏位之后发送，这两者走原版数据包。
 */
public record OpenRefitS2CPayload(boolean secondary) implements CustomPayload {
    public static final Id<OpenRefitS2CPayload> ID = new Id<>(SparkDLC.id("team_fight_open_refit"));
    public static final PacketCodec<RegistryByteBuf, OpenRefitS2CPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOL, OpenRefitS2CPayload::secondary,
            OpenRefitS2CPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
