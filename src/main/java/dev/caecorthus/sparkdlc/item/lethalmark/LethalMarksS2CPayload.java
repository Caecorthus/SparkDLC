package dev.caecorthus.sparkdlc.item.lethalmark;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Uuids;

import java.util.List;
import java.util.UUID;

/**
 * The players the receiving player's next hit would kill ({@link LethalMarks}), sent to that player alone and only when
 * the list changes; an empty list ends every outline. / 接收者下一击就能杀死的玩家（{@link LethalMarks}），只发给该玩家本人，
 * 且仅在名单变化时发送；空名单结束所有描边。
 */
public record LethalMarksS2CPayload(List<UUID> victims) implements CustomPayload {
    public static final Id<LethalMarksS2CPayload> ID = new Id<>(SparkDLC.id("lethal_marks"));
    public static final PacketCodec<RegistryByteBuf, LethalMarksS2CPayload> CODEC = PacketCodec.tuple(
            Uuids.PACKET_CODEC.collect(PacketCodecs.toList()), LethalMarksS2CPayload::victims,
            LethalMarksS2CPayload::new);

    public LethalMarksS2CPayload {
        victims = List.copyOf(victims);
    }

    @Override
    public Id<LethalMarksS2CPayload> getId() {
        return ID;
    }
}
