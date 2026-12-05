package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

import java.util.List;

/**
 * Opens the administrator's armor-set editor ({@code /sparkdlc:teamFight armorSet}) with the sets as they are stored.
 * 打开管理员的护甲套编辑界面（{@code /sparkdlc:teamFight armorSet}），带上当前保存的各套护甲。
 */
public record OpenArmorSetsS2CPayload(List<ArmorSet> armorSets) implements CustomPayload {
    public static final Id<OpenArmorSetsS2CPayload> ID = new Id<>(SparkDLC.id("team_fight_open_armor_sets"));
    public static final PacketCodec<RegistryByteBuf, OpenArmorSetsS2CPayload> CODEC = PacketCodec.tuple(
            ArmorSet.LIST_CODEC, OpenArmorSetsS2CPayload::armorSets,
            OpenArmorSetsS2CPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
