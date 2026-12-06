package dev.caecorthus.sparkdlc.gamemode.teamfight.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSetEdit;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

import java.util.List;

/**
 * The whole list of armor sets an administrator saved in the editor; it replaces the stored list. It carries no
 * item: every piece is named by where the server finds it ({@link ArmorSetEdit}), so a piece can only be something
 * the administrator really holds or a piece that is already stored. Only an administrator may send it and the server
 * checks that again ({@code TeamFightService.saveArmorSets}).
 * 管理员在编辑界面保存的整份护甲套列表；它会替换已保存的列表。它不携带任何物品：每个部件都以“服务端到哪里取”的方式指明
 * （{@link ArmorSetEdit}），因此部件只能是管理员确实持有的物品，或已经保存的部件。只有管理员可以发送，服务端会再次校验
 * （{@code TeamFightService.saveArmorSets}）。
 */
public record SaveArmorSetsC2SPayload(List<ArmorSetEdit> armorSets) implements CustomPayload {
    public static final Id<SaveArmorSetsC2SPayload> ID = new Id<>(SparkDLC.id("team_fight_save_armor_sets"));
    public static final PacketCodec<RegistryByteBuf, SaveArmorSetsC2SPayload> CODEC = PacketCodec.tuple(
            ArmorSetEdit.LIST_CODEC, SaveArmorSetsC2SPayload::armorSets,
            SaveArmorSetsC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
