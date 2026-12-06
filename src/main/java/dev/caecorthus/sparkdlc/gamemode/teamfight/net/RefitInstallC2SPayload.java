package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * A click on an attachment in the refit screen's list of everything the catalog offers for the preview gun: install
 * {@code attachment} in {@code slot}. The server checks the pair against the catalog ({@code TeamFightRefit.install});
 * taking an attachment off goes through TACZ's own unload message.
 * 在改枪界面“目录为预览枪提供的全部配件”列表中点击某个配件：把 {@code attachment} 装到 {@code slot}。服务端会按目录校验这一对
 * （{@code TeamFightRefit.install}）；卸下配件走 TACZ 自己的卸载消息。
 */
public record RefitInstallC2SPayload(GunSlot slot, Identifier attachment) implements CustomPayload {
    public static final Id<RefitInstallC2SPayload> ID = new Id<>(SparkDLC.id("team_fight_refit_install"));
    public static final PacketCodec<RegistryByteBuf, RefitInstallC2SPayload> CODEC = PacketCodec.tuple(
            GunSlot.PACKET_CODEC, RefitInstallC2SPayload::slot,
            Identifier.PACKET_CODEC, RefitInstallC2SPayload::attachment,
            RefitInstallC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
