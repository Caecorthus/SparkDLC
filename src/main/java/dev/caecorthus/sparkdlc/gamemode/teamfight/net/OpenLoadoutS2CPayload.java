package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

import java.util.List;

/**
 * Opens the loadout screen ({@code /sparkdlc:loadOut}): the guns and attachments the server offers, the armor sets
 * the administrators offer, and the player's stored loadout, already sanitized against both.
 * 打开配装界面（{@code /sparkdlc:loadOut}）：服务端提供的枪械与配件、管理员提供的护甲套，以及玩家已保存、且已按两者校正过的配装。
 */
public record OpenLoadoutS2CPayload(GunCatalog catalog, List<ArmorSet> armorSets, Loadout loadout)
        implements CustomPayload {
    public static final Id<OpenLoadoutS2CPayload> ID = new Id<>(SparkDLC.id("team_fight_open_loadout"));
    public static final PacketCodec<RegistryByteBuf, OpenLoadoutS2CPayload> CODEC = PacketCodec.tuple(
            GunCatalog.PACKET_CODEC, OpenLoadoutS2CPayload::catalog,
            ArmorSet.LIST_CODEC, OpenLoadoutS2CPayload::armorSets,
            Loadout.PACKET_CODEC, OpenLoadoutS2CPayload::loadout,
            OpenLoadoutS2CPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
