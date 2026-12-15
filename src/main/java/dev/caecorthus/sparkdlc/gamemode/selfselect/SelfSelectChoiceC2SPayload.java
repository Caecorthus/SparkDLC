package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/**
 * Client to server: the player's pick in the self-select opening, an index into the roles offered to their group
 * ({@link SelfSelectComponent.View#options()}). The server accepts it only from a player whose seat picks, while picks
 * are open; a later pick replaces the earlier one.
 * 客户端 → 服务端：玩家在自选开局阶段的选择，为其分组可选身份（{@link SelfSelectComponent.View#options()}）的下标。服务端只在
 * 选择开放期间、且只接受可自选分组的玩家发来的选择；后一次选择覆盖前一次。
 */
public record SelfSelectChoiceC2SPayload(int index) implements CustomPayload {
    public static final Id<SelfSelectChoiceC2SPayload> ID = new Id<>(SparkDLC.id("self_select_choice"));
    public static final PacketCodec<RegistryByteBuf, SelfSelectChoiceC2SPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, SelfSelectChoiceC2SPayload::index,
            SelfSelectChoiceC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
