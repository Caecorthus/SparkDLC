package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog.AttachmentEntry;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog.GunEntry;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * What the server would send with the two team fight screens, made up for
 * {@code ./gradlew runHudSnapshot -PhudSnapshotMode=teamfight} ({@link TeamFightSnapshotScene}). TACZ is not on the dev
 * runtime, so the gun and attachment ids name no item: the screens draw them as dashed sockets with the id's path, and
 * the catalog only has to give every list, chip, ammunition number, attachment pip and slot something to show. The
 * armor sets use vanilla armor and, for the headset place, the first item the headset slot itself takes
 * ({@code HeadsetSlots.acceptsType}); a set may hold any item in any place, the made-up ones just look like armor.
 * 为 {@code ./gradlew runHudSnapshot -PhudSnapshotMode=teamfight}（{@link TeamFightSnapshotScene}）编造的、服务端随两个团队战界面
 * 发送的内容。开发运行环境没有 TACZ，因此枪械与配件 id 不对应任何物品：界面把它们画成虚线插座并显示 id 路径，目录只需让每个列表、
 * 筛选标签、弹药数字、配件点与配件槽都有内容可显示。护甲套使用原版护甲；耳机位置使用耳机槽本身接受的第一个物品
 * （{@code HeadsetSlots.acceptsType}）；护甲套的任何位置都可以放任何物品，这里编造的几套只是看起来像护甲。
 */
final class TeamFightSnapshotData {
    private static final String TACZ = "tacz";

    /** The first set: every place filled; the stored loadout wears it. / 第一套：每个位置都有物品；已存配装选用它。 */
    static final String FIRST_SET = "Assault";
    /**
     * The second set: a name of exactly {@link Loadout#MAX_NAME_LENGTH} characters, and no headset.
     * 第二套：名称恰好为 {@link Loadout#MAX_NAME_LENGTH} 个字符，且没有耳机。
     */
    static final String LONG_SET = "Heavy Breacher Mk.II Ops";
    /** The third set: a Chinese name, and no leg armor. / 第三套：中文名称，且没有腿甲。 */
    static final String THIRD_SET = "侦察兵";

    /** The primary gun of the stored loadout and how many attachments it carries. / 已存配装的主武器及其配件数量。 */
    static final int PRIMARY_ATTACHMENTS = 4;

    private TeamFightSnapshotData() {
    }

    /**
     * Fourteen guns over TACZ's seven tab types and twenty-one attachments over the six slots; each gun takes a
     * subset (the sniper rifles only a scope and a muzzle, the AK no laser), so unusable slots show as well.
     * 十四把枪覆盖 TACZ 的七种分类，二十一个配件覆盖六个槽位；每把枪只能装其中一部分（狙击步枪只有瞄具与枪口，AK 没有激光），
     * 因此不可用的槽位也会出现。
     */
    static GunCatalog catalog() {
        List<AttachmentEntry> attachments = new ArrayList<>();
        attachments(attachments, GunSlot.SCOPE, "sight_exp3", "sight_552", "scope_acog_ta31", "scope_standard_8x",
                "sight_rmr_dot");
        attachments(attachments, GunSlot.MUZZLE, "muzzle_silencer_ursus", "muzzle_brake_cyclone_d2",
                "muzzle_compensator_trident", "muzzle_silencer_mirage");
        attachments(attachments, GunSlot.STOCK, "stock_tactical_ar", "stock_carbon_bone_c5", "stock_militech_b5");
        attachments(attachments, GunSlot.GRIP, "grip_vertical_talon", "grip_magpul_afg_2", "grip_rk6");
        attachments(attachments, GunSlot.LASER, "laser_compact", "laser_lopro", "laser_nightstick");
        attachments(attachments, GunSlot.EXTENDED_MAG, "extended_mag_1", "extended_mag_2", "extended_mag_3");

        List<GunEntry> guns = new ArrayList<>();
        guns.add(gun(attachments, "m4a1", "rifle", 30, 120, "sight_exp3", "sight_552", "scope_acog_ta31",
                "scope_standard_8x", "muzzle_silencer_ursus", "muzzle_brake_cyclone_d2", "muzzle_compensator_trident",
                "stock_tactical_ar", "stock_carbon_bone_c5", "stock_militech_b5", "grip_vertical_talon",
                "grip_magpul_afg_2", "grip_rk6", "laser_compact", "laser_lopro", "extended_mag_1", "extended_mag_2",
                "extended_mag_3"));
        guns.add(gun(attachments, "ak47", "rifle", 30, 120, "sight_exp3", "sight_552", "scope_acog_ta31",
                "muzzle_silencer_ursus", "muzzle_brake_cyclone_d2", "stock_tactical_ar", "grip_vertical_talon",
                "grip_magpul_afg_2", "extended_mag_1", "extended_mag_2"));
        guns.add(gun(attachments, "scar_l", "rifle", 30, 120, "sight_exp3", "sight_552", "scope_acog_ta31",
                "scope_standard_8x", "muzzle_silencer_ursus", "muzzle_compensator_trident", "stock_carbon_bone_c5",
                "stock_militech_b5", "grip_vertical_talon", "grip_rk6", "laser_compact", "extended_mag_1",
                "extended_mag_2", "extended_mag_3"));
        guns.add(gun(attachments, "ump45", "smg", 25, 125, "sight_exp3", "sight_552", "muzzle_silencer_ursus",
                "muzzle_silencer_mirage", "stock_tactical_ar", "grip_vertical_talon", "laser_compact", "laser_lopro",
                "extended_mag_1", "extended_mag_2"));
        guns.add(gun(attachments, "hk_mp5a5", "smg", 30, 150, "sight_exp3", "sight_552", "muzzle_silencer_ursus",
                "stock_militech_b5", "grip_magpul_afg_2", "laser_lopro", "extended_mag_1", "extended_mag_2",
                "extended_mag_3"));
        guns.add(gun(attachments, "mk14", "dmr", 20, 80, "sight_exp3", "scope_acog_ta31", "scope_standard_8x",
                "muzzle_brake_cyclone_d2", "muzzle_compensator_trident", "stock_carbon_bone_c5", "grip_rk6",
                "extended_mag_1"));
        guns.add(gun(attachments, "m95", "sniper", 5, 25, "scope_acog_ta31", "scope_standard_8x",
                "muzzle_brake_cyclone_d2"));
        guns.add(gun(attachments, "ai_awp", "sniper", 5, 30, "scope_acog_ta31", "scope_standard_8x",
                "muzzle_silencer_ursus"));
        guns.add(gun(attachments, "aa12", "shotgun", 8, 40, "sight_exp3", "sight_552", "muzzle_compensator_trident",
                "grip_vertical_talon", "laser_compact", "extended_mag_1", "extended_mag_2"));
        guns.add(gun(attachments, "m870", "shotgun", 5, 30, "sight_exp3", "muzzle_silencer_ursus",
                "stock_tactical_ar"));
        guns.add(gun(attachments, "m249", "mg", 100, 200, "sight_exp3", "sight_552", "scope_acog_ta31",
                "muzzle_brake_cyclone_d2", "grip_vertical_talon", "extended_mag_1"));
        guns.add(gun(attachments, "glock_17", GunCatalog.PISTOL_TYPE, 17, 68, "sight_rmr_dot",
                "muzzle_silencer_mirage", "laser_nightstick", "extended_mag_1", "extended_mag_2"));
        guns.add(gun(attachments, "deagle", GunCatalog.PISTOL_TYPE, 7, 35, "sight_rmr_dot", "laser_nightstick"));
        guns.add(gun(attachments, "cz75", GunCatalog.PISTOL_TYPE, 16, 64, "sight_rmr_dot", "muzzle_silencer_mirage",
                "laser_nightstick", "extended_mag_1"));
        return new GunCatalog(attachments, guns);
    }

    /**
     * The stored loadout: an M4A1 with {@link #PRIMARY_ATTACHMENTS} of its six slots filled, a Glock 17 with two, a
     * knife and a grenade, and the first armor set.
     * 已存配装：六个槽位装了 {@link #PRIMARY_ATTACHMENTS} 个的 M4A1、装了两个的 Glock 17、一把刀与一枚手雷，以及第一套护甲。
     */
    static Loadout loadout() {
        GunChoice primary = GunChoice.bare(tacz("m4a1"))
                .with(GunSlot.SCOPE, tacz("scope_acog_ta31"))
                .with(GunSlot.MUZZLE, tacz("muzzle_silencer_ursus"))
                .with(GunSlot.GRIP, tacz("grip_vertical_talon"))
                .with(GunSlot.EXTENDED_MAG, tacz("extended_mag_2"));
        GunChoice secondary = GunChoice.bare(tacz("glock_17"))
                .with(GunSlot.SCOPE, tacz("sight_rmr_dot"))
                .with(GunSlot.LASER, tacz("laser_nightstick"));
        return new Loadout(Optional.of(primary), Optional.of(secondary), GearItem.KNIFE.bit() | GearItem.M67.bit(),
                FIRST_SET);
    }

    /** The three sets, in list order: {@link #FIRST_SET}, {@link #LONG_SET}, {@link #THIRD_SET}. / 三套护甲，按列表顺序。 */
    static List<ArmorSet> armorSets() {
        ItemStack headset = headset();
        return List.of(
                new ArmorSet(FIRST_SET, List.of(vanilla("iron_helmet"), vanilla("iron_chestplate"),
                        vanilla("iron_leggings"), vanilla("iron_boots"), headset)),
                new ArmorSet(LONG_SET, List.of(vanilla("diamond_helmet"), vanilla("diamond_chestplate"),
                        vanilla("netherite_leggings"), vanilla("netherite_boots"), nothing())),
                new ArmorSet(THIRD_SET, List.of(vanilla("leather_helmet"), vanilla("chainmail_chestplate"), nothing(),
                        vanilla("golden_boots"), headset)));
    }

    private static Identifier tacz(String path) {
        return Identifier.of(TACZ, path);
    }

    private static ItemStack vanilla(String path) {
        return Registries.ITEM.get(Identifier.ofVanilla(path)).getDefaultStack();
    }

    private static ItemStack nothing() {
        return ItemStack.EMPTY;
    }

    /**
     * The first registered item the headset slot takes (the earplugs or the ComTac), or nothing when there is none. A
     * set's headset place takes any item; this one just is what a player would wear there.
     * 耳机槽接受的第一个已注册物品（耳塞或 ComTac）；没有时为空。护甲套的耳机位置可以放任何物品，这里只是选用玩家会戴在那里的物品。
     */
    private static ItemStack headset() {
        for (Item item : Registries.ITEM) {
            if (HeadsetSlots.acceptsType(item.getClass())) {
                return item.getDefaultStack();
            }
        }
        return nothing();
    }

    private static void attachments(List<AttachmentEntry> catalog, GunSlot slot, String... paths) {
        for (String path : paths) {
            catalog.add(new AttachmentEntry(tacz(path), slot));
        }
    }

    /** A gun that takes the named attachments of {@code catalog}. / 一把能装 {@code catalog} 中所列配件的枪。 */
    private static GunEntry gun(List<AttachmentEntry> catalog, String path, String type, int magazine, int reserve,
            String... attachmentPaths) {
        List<Integer> indices = new ArrayList<>(attachmentPaths.length);
        for (String attachmentPath : attachmentPaths) {
            Identifier id = tacz(attachmentPath);
            int index = -1;
            for (int i = 0; i < catalog.size(); i++) {
                if (catalog.get(i).id().equals(id)) {
                    index = i;
                    break;
                }
            }
            if (index < 0) {
                throw new IllegalStateException("gun " + path + " names an attachment the catalog lacks: " + id);
            }
            indices.add(index);
        }
        return new GunEntry(tacz(path), type, magazine, reserve, indices);
    }
}
