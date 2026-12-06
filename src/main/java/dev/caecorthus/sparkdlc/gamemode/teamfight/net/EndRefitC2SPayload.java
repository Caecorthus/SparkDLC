package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/**
 * The refit screen closed. The server reads the attachments off the preview gun into the player's loadout, takes
 * the preview gun back and opens the loadout screen again ({@code TeamFightRefit.end}).
 * 改枪界面已关闭。服务端把预览枪上的配件读入玩家的配装，收回预览枪，并重新打开配装界面（{@code TeamFightRefit.end}）。
 */
public record EndRefitC2SPayload() implements CustomPayload {
    public static final EndRefitC2SPayload INSTANCE = new EndRefitC2SPayload();
    public static final Id<EndRefitC2SPayload> ID = new Id<>(SparkDLC.id("team_fight_end_refit"));
    public static final PacketCodec<RegistryByteBuf, EndRefitC2SPayload> CODEC = PacketCodec.unit(INSTANCE);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
