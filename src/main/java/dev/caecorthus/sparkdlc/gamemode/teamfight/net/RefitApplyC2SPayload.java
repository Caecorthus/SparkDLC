package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/**
 * A refit preset or a refit code applied in the refit screen (owner 2026-12-09): the preview gun becomes
 * {@code choice}, every slot at once, possibly another gun of the same place (primary or secondary). A wish: the
 * server keeps only what its catalog grants ({@code TeamFightRefit.apply}). The code itself never travels; the client
 * reads it against the catalog it was sent.
 * 在改枪界面应用改枪方案或改枪码（所有者 2026-12-09）：预览枪一次性变为 {@code choice} 的全部槽位，也可以换成同一位置（主武器或
 * 副武器）的另一把枪。这只是愿望：服务端只保留其目录准许的部分（{@code TeamFightRefit.apply}）。改枪码本身从不传输；客户端依据
 * 收到的目录解读它。
 */
public record RefitApplyC2SPayload(GunChoice choice) implements CustomPayload {
    public static final Id<RefitApplyC2SPayload> ID = new Id<>(SparkDLC.id("team_fight_refit_apply"));
    public static final PacketCodec<RegistryByteBuf, RefitApplyC2SPayload> CODEC = PacketCodec.tuple(
            GunChoice.PACKET_CODEC, RefitApplyC2SPayload::choice,
            RefitApplyC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
