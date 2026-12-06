package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/**
 * The loadout screen's "refit" button (owner 2026-12-05: guns are refitted in TACZ's own refit screen). The server
 * stores {@code loadout} like a save, lends the player a preview copy of its primary or secondary gun and answers
 * with {@link OpenRefitS2CPayload} ({@code TeamFightRefit.start}).
 * 配装界面的“改装”按钮（所有者 2026-12-05：枪械在 TACZ 自己的改枪界面中改装）。服务端像保存一样存下 {@code loadout}，借给玩家一把
 * 主武器或副武器的预览枪，并以 {@link OpenRefitS2CPayload} 作答（{@code TeamFightRefit.start}）。
 */
public record StartRefitC2SPayload(Loadout loadout, boolean secondary) implements CustomPayload {
    public static final Id<StartRefitC2SPayload> ID = new Id<>(SparkDLC.id("team_fight_start_refit"));
    public static final PacketCodec<RegistryByteBuf, StartRefitC2SPayload> CODEC = PacketCodec.tuple(
            Loadout.PACKET_CODEC, StartRefitC2SPayload::loadout,
            PacketCodecs.BOOL, StartRefitC2SPayload::secondary,
            StartRefitC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
