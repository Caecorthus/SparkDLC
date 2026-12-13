package dev.caecorthus.sparkdlc.client.settings;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.sound.EventSoundGroup;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * How the audio page lays out the event sound groups: train and round sounds first, then role moments by faction and
 * traits by category, each row named "role · sound" with the role's guide colour. Each row names the mod whose sounds
 * it scales: Wathe (a required dependency) or SparkDLC itself ({@link #OWN}); the audio page shows "From ..." only for
 * Wathe's rows. Role names come from the role's own lang key (the guide's nameKey), with an English fallback; colours
 * copy the guide entries' {@code color}.
 * 音频页如何排列事件音效分组：先列车与回合，再按阵营排角色时刻、按分类排天赋；每行写成「角色 · 声音」并配上角色在
 * 指南里的颜色。每行标明其缩放的声音所属的模组：Wathe（必需依赖）或 SparkDLC 自身（{@link #OWN}）；音频页只为 Wathe
 * 的行显示「来自……」。角色名取自角色自己的 lang 键（即指南的 nameKey），并带英文后备；颜色照抄指南条目的 {@code color}。
 */
final class EventVolumeRows {
    /** The mod id of the rows for SparkDLC's own sounds. / SparkDLC 自身声音所在行的模组 id。 */
    static final String OWN = SparkDLC.MOD_ID;

    /** Audio page sections, in display order; ids key the remembered folded state. 音频页分节，按显示顺序。 */
    enum Section {
        TRAIN_AND_ROUND("train_round"),
        /** The rest of Wathe's own library, split by what a player would want to turn down. / Wathe 其余音频，按玩家想调的维度分。 */
        WATHE_SFX("wathe_sfx"),
        ROLE_ANY("role_any"),
        /**
         * The mod's own sounds that belong to no one role: the M67 (sold in most killer shops) and sabotage (the whole
         * killer tablet network), 2026-12-01; the M16A4 bonus rifle (no loadout or shop), 2026-12-02; the time stop
         * (heard by everyone, whoever stops time), 2026-12-08.
         * 本模组不属于单个角色的声音：M67（大多数杀手商店有售）与破坏（整个杀手平板网络），2026-12-01；M16A4 彩蛋步枪
         * （不在任何开局装备或商店中），2026-12-02；时停（无论谁停止时间，所有人都会听到），2026-12-08。
         */
        GEAR("gear"),
        ROLE_KILLER("role_killer"),
        ROLE_NEUTRAL("role_neutral"),
        /**
         * Team Jiahao (Corrupt Cop, Insider, Sphinx Hao), its own Wathe faction since 2026-11-04.
         * 嘉豪阵营（黑警、内应、狮身豪），自 2026-11-04 起独立。
         */
        ROLE_JIAHAO("role_jiahao"),
        ROLE_CIVILIAN("role_civilian"),
        TRAIT_CIVILIAN("trait_civilian");

        private final String id;

        Section(String id) {
            this.id = id;
        }

        String id() {
            return id;
        }

        String titleKey() {
            return "screen.sparkdlc.settings.group." + id;
        }
    }

    /**
     * One slider row.
     *
     * @param group       the volume group it controls / 控制的音量分组
     * @param section     where it sits / 所在分节
     * @param mod         the mod id whose sounds it scales / 声音所属模组 id
     * @param whoKey      lang key of the role or trait, or null for a plain row / 角色或天赋名的 lang 键，普通行为 null
     * @param whoFallback English name used if that key is missing / 该键缺失时使用的英文名
     * @param colour      the role's guide colour as RGB, 0 for none / 角色在指南中的颜色，0 为无
     * @param preview     a representative sound and the category the game plays it on / 代表性声音及其在游戏中的分类
     */
    record Row(EventSoundGroup group, Section section, String mod, @Nullable String whoKey, String whoFallback,
               int colour, Sample preview) {
    }

    /** A sample: sound event id and its in-game category. 试听样本：声音事件 id 与游戏内分类。 */
    record Sample(String sound, SoundCategory category) {
        Identifier id() {
            return Identifier.of(sound);
        }
    }

    private static Sample sample(String sound, SoundCategory category) {
        return new Sample(sound, category);
    }

    static final List<Row> ROWS = List.of(
            plain(EventSoundGroup.TRAIN_INSIDE, Section.TRAIN_AND_ROUND, "wathe",
                    sample("wathe:ambient.train.inside", SoundCategory.AMBIENT)),
            plain(EventSoundGroup.TRAIN_OUTSIDE, Section.TRAIN_AND_ROUND, "wathe",
                    sample("wathe:ambient.train.outside", SoundCategory.AMBIENT)),
            plain(EventSoundGroup.TRAIN_HORN, Section.TRAIN_AND_ROUND, "wathe",
                    sample("wathe:ambient.train.horn", SoundCategory.AMBIENT)),
            plain(EventSoundGroup.BLACKOUT, Section.TRAIN_AND_ROUND, "wathe",
                    sample("wathe:ambient.blackout", SoundCategory.PLAYERS)),
            plain(EventSoundGroup.ROUND_MUSIC, Section.TRAIN_AND_ROUND, "wathe",
                    sample("wathe:ui.riser", SoundCategory.MASTER)),

            plain(EventSoundGroup.WATHE_DOOR, Section.WATHE_SFX, "wathe",
                    sample("wathe:block.door.toggle", SoundCategory.BLOCKS)),
            plain(EventSoundGroup.WATHE_LOCK, Section.WATHE_SFX, "wathe",
                    sample("wathe:item.lockpick.door", SoundCategory.BLOCKS)),
            plain(EventSoundGroup.WATHE_BLOCK, Section.WATHE_SFX, "wathe",
                    sample("wathe:block.vent_shaft.break", SoundCategory.BLOCKS)),
            plain(EventSoundGroup.WATHE_MELEE, Section.WATHE_SFX, "wathe",
                    sample("wathe:item.knife.stab", SoundCategory.PLAYERS)),
            plain(EventSoundGroup.WATHE_GUN, Section.WATHE_SFX, "wathe",
                    sample("wathe:item.revolver.shoot", SoundCategory.PLAYERS)),
            plain(EventSoundGroup.WATHE_THROWABLE, Section.WATHE_SFX, "wathe",
                    sample("wathe:item.grenade.explode", SoundCategory.PLAYERS)),
            plain(EventSoundGroup.WATHE_UI, Section.WATHE_SFX, "wathe",
                    sample("wathe:ui.shop.buy", SoundCategory.PLAYERS)),

            plain(EventSoundGroup.PSYCHO_MODE, Section.ROLE_ANY, "wathe",
                    sample("wathe:ambient.psycho_drone", SoundCategory.AMBIENT)),
            plain(EventSoundGroup.SHIELD_CLANG, Section.ROLE_ANY, "wathe",
                    sample("wathe:item.psycho.armour", SoundCategory.MASTER)),

            plain(EventSoundGroup.M67_GRENADE, Section.GEAR, OWN,
                    sample("sparkdlc:item.m67.explode", SoundCategory.PLAYERS)),
            plain(EventSoundGroup.SABOTAGE, Section.GEAR, OWN,
                    sample("sparkdlc:block.circuit_breaker.trip", SoundCategory.BLOCKS)),
            plain(EventSoundGroup.M16A4_RIFLE, Section.GEAR, OWN,
                    sample("sparkdlc:item.m16a4.shoot", SoundCategory.PLAYERS)),
            plain(EventSoundGroup.TIME_STOP, Section.GEAR, OWN,
                    sample("sparkdlc:time_stop", SoundCategory.PLAYERS)),

            role(EventSoundGroup.BELL_RINGER_TOLL, Section.ROLE_KILLER, OWN,
                    "announcement.role.bell_ringer", "Bell Ringer", 0x8C6D3F,
                    sample("sparkdlc:ambient.bell_ringer_toll", SoundCategory.PLAYERS)),
            role(EventSoundGroup.TIME_STEALER_CHIME, Section.ROLE_KILLER, OWN,
                    "announcement.role.time_stealer", "Time Stealer", 0x2E8B7A,
                    sample("sparkdlc:ambient.time_stealer_chime", SoundCategory.PLAYERS)),
            role(EventSoundGroup.REMILIA_PSYCHO_MUSIC, Section.ROLE_KILLER, OWN,
                    "announcement.role.remilia", "Remilia", 0x716279,
                    sample("sparkdlc:ambient.remilia_psycho_music", SoundCategory.AMBIENT)),
            role(EventSoundGroup.CAT_KILLER_PSYCHO_MUSIC, Section.ROLE_KILLER, OWN,
                    "announcement.role.cat_killer", "Catgirl Killer", 0xFF508C,
                    sample("sparkdlc:ambient.cat_killer_psycho_music", SoundCategory.AMBIENT)),
            role(EventSoundGroup.SACK_GHOST_REALM_MUSIC, Section.ROLE_KILLER, OWN,
                    "announcement.role.sack_ghost", "Sack Ghost", 0x4B0082,
                    sample("sparkdlc:ambient.sack_ghost_realm_music", SoundCategory.AMBIENT)),
            role(EventSoundGroup.DIO_ENTRANCE, Section.ROLE_KILLER, OWN,
                    "announcement.role.dio", "Dio", 0xFFD700,
                    sample("sparkdlc:ambient.dio_entrance", SoundCategory.PLAYERS)),
            role(EventSoundGroup.BOMBER_DRONE, Section.ROLE_KILLER, OWN,
                    "announcement.role.bomber", "Bomber", 0x323232,
                    sample("sparkdlc:entity.bomb_drone.loop", SoundCategory.PLAYERS)),
            role(EventSoundGroup.PARTYGOER, Section.ROLE_KILLER, OWN,
                    "announcement.role.party_animal", "Party Animal", 0xFF5AC8,
                    sample("sparkdlc:entity.partygoer.spawn", SoundCategory.HOSTILE)),
            role(EventSoundGroup.HUNTER_SHOTGUN, Section.ROLE_KILLER, OWN,
                    "announcement.role.hunter", "Hunter", 0x60543C,
                    sample("sparkdlc:item.double_barrel.shot", SoundCategory.PLAYERS)),
            role(EventSoundGroup.SPECTER_OTHERWORLD_BGM, Section.ROLE_KILLER, OWN,
                    "announcement.role.specter", "Specter", 0x8A4236,
                    sample("sparkdlc:ambient.specter_otherworld_bgm_0", SoundCategory.AMBIENT)),
            role(EventSoundGroup.MINI_WITHER, Section.ROLE_KILLER, OWN,
                    "announcement.role.witch_maiden", "Witch Maiden", 0xB04A8B,
                    sample("sparkdlc:mini_wither.summon", SoundCategory.PLAYERS)),
            role(EventSoundGroup.DREAM_MASK_MUSIC, Section.ROLE_KILLER, OWN,
                    "announcement.role.dream", "Dream", 0x4EBA12,
                    sample("sparkdlc:ambient.dream_mask_music", SoundCategory.AMBIENT)),

            role(EventSoundGroup.JESTER_MOMENT, Section.ROLE_NEUTRAL, "noellesroles",
                    "announcement.role.jester", "Jester", 0xF8C8DC,
                    sample("noellesroles:ambient.jester_laugh", SoundCategory.MASTER)),
            role(EventSoundGroup.SHADOW_JESTER_FINALE, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.shadow_jester", "Shadow Jester", 0xBE1E5A,
                    sample("sparkdlc:ambient.shadow_jester", SoundCategory.AMBIENT)),
            role(EventSoundGroup.VULTURE_CURSE, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.vulture", "Vulture", 0xB56700,
                    sample("sparkdlc:vulture.super_curse", SoundCategory.PLAYERS)),
            role(EventSoundGroup.FERRYMAN_PARDON, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.charon", "Charon", 0x547284,
                    sample("sparkdlc:item.shield.block", SoundCategory.PLAYERS)),
            role(EventSoundGroup.RIVAL_BLADES, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.rival_blades", "Rival Blades", 0xE63946,
                    sample("sparkdlc:rival_blades.sword_parry_1", SoundCategory.PLAYERS)),
            role(EventSoundGroup.LONE_WALKER_MOMENT, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.sparkdlc.lone_walker", "Lone Walker", 0x9F0000,
                    sample("sparkdlc:music.lone_walker", SoundCategory.AMBIENT)),
            role(EventSoundGroup.TAOTIE_HEAD, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.taotie", "Taotie", 0x8B4513,
                    sample("sparkdlc:entity.taotie_head.bonk", SoundCategory.PLAYERS)),
            role(EventSoundGroup.DUAL_FACED_MUSIC, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.dual_faced", "Two-Faced Players", 0xD68CB9,
                    sample("sparkdlc:music.dual_faced_curtain", SoundCategory.AMBIENT)),
            role(EventSoundGroup.STOWAWAY_WHISTLE, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.stowaway", "Stowaway", 0x6E8B6E,
                    sample("sparkdlc:player.stowaway_whistle", SoundCategory.PLAYERS)),
            role(EventSoundGroup.FURANDORU_CLOCK_MUSIC, Section.ROLE_NEUTRAL, OWN,
                    "announcement.role.furandoru", "Flandre", 0xB19982,
                    sample("sparkdlc:ambient.furandoru_clock_music", SoundCategory.AMBIENT)),

            role(EventSoundGroup.CORRUPT_COP_MOMENT, Section.ROLE_JIAHAO, "noellesroles",
                    "announcement.role.corrupt_cop", "Corrupt Cop", 0x193264,
                    sample("noellesroles:music.corrupt_cop_moment_1", SoundCategory.AMBIENT)),
            role(EventSoundGroup.ARROGANT_ASF_MUSIC, Section.ROLE_JIAHAO, OWN,
                    "announcement.role.corrupt_cop", "Corrupt Cop", 0x193264,
                    sample("sparkdlc:music.takediskrush", SoundCategory.AMBIENT)),
            role(EventSoundGroup.SPHINX_HAO_FADE, Section.ROLE_JIAHAO, OWN,
                    "announcement.role.sphinx_hao", "Sphinx Hao", 0xFF7F50,
                    sample("sparkdlc:music.sphinx_hao_fade", SoundCategory.AMBIENT)),
            role(EventSoundGroup.M1903A4_RIFLE, Section.ROLE_JIAHAO, OWN,
                    "announcement.role.sniper", "Sniper", 0xA5B382,
                    sample("sparkdlc:item.m1903a4.shoot", SoundCategory.PLAYERS)),

            role(EventSoundGroup.PIG_CHASE, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.pig_god", "Pig God", 0xF2A4FC,
                    sample("sparkdlc:skill.pig_chase", SoundCategory.PLAYERS)),
            role(EventSoundGroup.SAINT_BELL, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.saint", "Saint", 0xFCC690,
                    sample("sparkdlc:ambient.saint_bell", SoundCategory.PLAYERS)),
            role(EventSoundGroup.HOLY_FLASH_TINNITUS, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.saint", "Saint", 0xFCC690,
                    sample("sparkdlc:skill.holy_flash_tinnitus", SoundCategory.PLAYERS)),
            role(EventSoundGroup.USEC_RIFLE, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.usec", "USEC", 0xC69C72,
                    sample("sparkdlc:item.usec_rifle.shoot", SoundCategory.PLAYERS)),
            role(EventSoundGroup.SAVIOR_PISTOL, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.savior", "Savior", 0x18EADE,
                    sample("sparkdlc:item.savior_pistol.shoot", SoundCategory.PLAYERS)),
            role(EventSoundGroup.SAVIOR_LIGHTSABER, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.savior", "Savior", 0x18EADE,
                    sample("sparkdlc:item.savior_lightsaber.ignite", SoundCategory.PLAYERS)),
            role(EventSoundGroup.SEEKER_DEVICES, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.seeker", "Seeker", 0x9696FC,
                    sample("sparkdlc:seeker_car_break", SoundCategory.NEUTRAL)),
            role(EventSoundGroup.BLIND_CANE, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.blind", "Blind", 0xC0CCE4,
                    sample("sparkdlc:blind.cane_tap", SoundCategory.PLAYERS)),
            role(EventSoundGroup.BEAR_LAUNCHER, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.bear", "Bear", 0x7E7E3C,
                    sample("sparkdlc:bear.m32.fire", SoundCategory.PLAYERS)),
            role(EventSoundGroup.BEAR_GEAR, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.bear", "Bear", 0x7E7E3C,
                    sample("sparkdlc:bear.rys_t.visor_down", SoundCategory.PLAYERS)),
            role(EventSoundGroup.BEAR_TINNITUS, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.bear", "Bear", 0x7E7E3C,
                    sample("sparkdlc:bear.rys_t.tinnitus", SoundCategory.PLAYERS)),
            role(EventSoundGroup.KNIGHT_DUEL, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.knight", "Knight", 0xFFE9B0,
                    sample("sparkdlc:duel.sf", SoundCategory.MASTER)),
            role(EventSoundGroup.TOMATO, Section.ROLE_CIVILIAN, OWN,
                    "announcement.role.tomato_head", "Tomato Head", 0xDC3030,
                    sample("sparkdlc:item.tomato.splat", SoundCategory.PLAYERS)),

            role(EventSoundGroup.LAST_STAND_FINAL_MOMENT, Section.TRAIT_CIVILIAN, OWN,
                    "trait.sparkdlc.last_stand.name", "Last Stand", 0xFFFFFF,
                    sample("sparkdlc:music.final_moment", SoundCategory.MASTER)),
            role(EventSoundGroup.DEPRESSION_PSYCHO_RANGE, Section.TRAIT_CIVILIAN, OWN,
                    "trait.sparkdlc.depression.name", "Depression", 0x6B7280,
                    sample("sparkdlc:depression.docile_to_rage", SoundCategory.AMBIENT)),
            role(EventSoundGroup.DEPRESSION_PSYCHO_MUSIC, Section.TRAIT_CIVILIAN, OWN,
                    "trait.sparkdlc.depression.name", "Depression", 0x6B7280,
                    sample("sparkdlc:depression.blind_rage_chase", SoundCategory.AMBIENT)),
            role(EventSoundGroup.DEPRESSION_PSYCHO_ALERT, Section.TRAIT_CIVILIAN, OWN,
                    "trait.sparkdlc.depression.name", "Depression", 0x6B7280,
                    sample("sparkdlc:depression.player_was_seen", SoundCategory.AMBIENT))
    );

    /**
     * Groups kept in the catalog and the config but given no row, because nothing in the mod plays them:
     * the Grand Witch's ceremonial sword BGM is no longer started since the sword became a permanent reward
     * (f29ea44d, 2026-09-14). The catalog still scales the sound if it ever comes back.
     * 保留在目录和配置中、但不显示行的分组，因为本模组不会播放它们：仪礼剑改为常驻奖励后
     * （f29ea44d，2026-09-14），不再启动大魔女仪礼剑 BGM。若以后恢复播放，目录仍会按设置缩放它。
     */
    static final Set<EventSoundGroup> NOT_PLAYED = EnumSet.of(EventSoundGroup.GRAND_WITCH_CEREMONIAL_SWORD_BGM);

    private EventVolumeRows() {
    }

    private static Row plain(EventSoundGroup group, Section section, String mod, Sample preview) {
        return new Row(group, section, mod, null, "", 0, preview);
    }

    private static Row role(EventSoundGroup group, Section section, String mod, String whoKey, String whoFallback,
                            int colour, Sample preview) {
        return new Row(group, section, mod, whoKey, whoFallback, colour, preview);
    }

    /**
     * Rows that pass {@code shown} (in game: the sound manager knows the sample), grouped by section in display order.
     * 通过 {@code shown} 的行（游戏中：声音管理器认识该样本），按分节与显示顺序排列。
     */
    static List<List<Row>> visibleBySection(Predicate<Row> shown) {
        List<List<Row>> sections = new ArrayList<>();
        for (Section section : Section.values()) {
            List<Row> rows = new ArrayList<>();
            for (Row row : ROWS) {
                if (row.section() == section && shown.test(row)) {
                    rows.add(row);
                }
            }
            sections.add(rows);
        }
        return sections;
    }

    /** Groups that no row places (a programming error the tests catch). 没有被任何行放置的分组（由测试发现）。 */
    static Set<EventSoundGroup> unplaced() {
        Set<EventSoundGroup> missing = EnumSet.allOf(EventSoundGroup.class);
        ROWS.forEach(row -> missing.remove(row.group()));
        missing.removeAll(NOT_PLAYED);
        return missing;
    }
}
