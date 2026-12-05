package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/**
 * The loadout a player confirmed in the loadout screen. The server stores what of it is allowed
 * ({@code TeamFightLoadouts.sanitize}) and answers with a chat line; nothing else comes back.
 * 玩家在配装界面确认的配装。服务端保存其中被允许的部分（{@code TeamFightLoadouts.sanitize}），并以一行聊天信息作答；不再返回其他内容。
 */
public record SaveLoadoutC2SPayload(Loadout loadout) implements CustomPayload {
    public static final Id<SaveLoadoutC2SPayload> ID = new Id<>(SparkDLC.id("team_fight_save_loadout"));
    public static final PacketCodec<RegistryByteBuf, SaveLoadoutC2SPayload> CODEC = PacketCodec.tuple(
            Loadout.PACKET_CODEC, SaveLoadoutC2SPayload::loadout,
            SaveLoadoutC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
