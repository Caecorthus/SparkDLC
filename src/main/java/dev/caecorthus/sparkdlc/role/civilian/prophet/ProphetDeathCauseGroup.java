package dev.caecorthus.sparkdlc.role.civilian.prophet;

import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Fixed Prophecy answer groups; declaration order is the UI order and never depends on the round's roles.
 * Death reasons from outside this role are matched by id string only (NoellesRoles and the traits used to be
 * optional); unknown ids are OTHER.
 * 预言的固定死因分组；声明顺序即界面顺序，不随本局职业变化。本职业以外的死因只按 id 字符串匹配
 * （NoellesRoles 与词条曾是可选的）；未知 id 归为「其他」。
 */
public enum ProphetDeathCauseGroup {
    BLADE,
    GUNSHOT,
    THROWN,
    BLUNT,
    EXPLOSION,
    POISON,
    /** Bled out (body-health mode, owner 2026-12-01). / 失血而死（部位血量模式，所有者 2026-12-01）。 */
    BLEED_OUT,
    ACCIDENT,
    MENTAL,
    SUPERNATURAL,
    PENALTY,
    OTHER;

    // Ids verified against the kill sites of wathe-1.5.6-spark-1.21.1, NoellesRoles and this mod's traits and roles.
    // Every sparkdlc death reason must have an entry (owner-picked group); a local test fails when one is missing.
    // id 已对照 wathe-1.5.6-spark-1.21.1、NoellesRoles 以及本模组词条与职业的击杀调用核实。每个 sparkdlc
    // 死因都必须有条目（分组由所有者决定）；缺少条目时本地测试会失败。
    private static final Map<Identifier, ProphetDeathCauseGroup> BY_REASON = Map.ofEntries(
            entry("wathe:knife_stab", BLADE),
            entry("sparkdlc:ceremonial_blade", BLADE),
            entry("sparkdlc:ninja_knife_kill", BLADE),
            entry("sparkdlc:swordfish_stab", BLADE),
            // Savior (PR #200): the lightsaber is a blade, the pistol a gunshot. / 救世主（PR #200）：光剑为利刃，手枪为枪击。
            entry("sparkdlc:lightsaber_kill", BLADE),
            // 夏目安安's Mischief pencil (2026-12-04): a pencil stab, grouped with the blades.
            // 夏目安安的捣蛋鬼（2026-12-04）：铅笔的一刺，与利刃同组。
            entry("sparkdlc:mischief_pencil", BLADE),
            // The Rival Blades longblade (2026-12-08). / 对立双刃的长刀（2026-12-08）。
            entry("sparkdlc:rival_longblade", BLADE),
            // The Barbarian Blade (2026-12-09). / 野人利刃（2026-12-09）。
            entry("sparkdlc:barbarian_knife", BLADE),
            // The Ora Fist's 20th punch (2026-12-09): fists, with the blunt weapons. / 欧拉一拳的第 20 拳（2026-12-09）：拳头，与钝器同组。
            entry("sparkdlc:ora_fist", BLUNT),
            entry("wathe:gun_shot", GUNSHOT),
            entry("wathe:gun_shot_backfire", GUNSHOT),
            entry("sparkdlc:savior_pistol_kill", GUNSHOT),
            // Sphinx Hao "手"枪: the fist is fired from a pistol. / 狮身豪“手”枪：拳头由手枪射出。
            entry("sparkdlc:sphinx_hao_fist", GUNSHOT),
            // Witch Maiden crimson wither skull: a gunshot for every other system (owner Q5, 2026-10-20).
            // 巫女赤色凋灵之首：在其他系统中按枪击处理（所有者 Q5，2026-10-20）。
            entry("sparkdlc:crimson_wither_skull", GUNSHOT),
            entry("sparkdlc:ninja_shuriken_kill", THROWN),
            entry("noellesroles:throwing_axe", THROWN),
            // The Throwing Knife (2026-12-08), a thrown blade like the shuriken. / 飞刀（2026-12-08），与手里剑一样的投掷利刃。
            entry("sparkdlc:throwing_knife", THROWN),
            entry("wathe:bat_hit", BLUNT),
            entry("sparkdlc:mighty_force", BLUNT),
            // 二阶堂希罗's Rope strangle (2026-11-11): a bare-hands kill without a blade, grouped with the blunt ones.
            // 二阶堂希罗的绳索勒杀（2026-11-11）：不用利刃的徒手击杀，与钝器同组。
            entry("sparkdlc:strangled", BLUNT),
            entry("wathe:grenade", EXPLOSION),
            entry("noellesroles:bomb", EXPLOSION),
            // The bomb drone's blast (2026-12-14), its own reason since it stopped passing the timed bomb's.
            // 炸弹无人机的爆炸（2026-12-14），不再沿用定时炸弹的死因后的自有死因。
            entry("sparkdlc:drone_explosion", EXPLOSION),
            // Potion Gunner TR shell and launcher backblast; the gunner is the responsible player (owner 2026-10-03).
            // 药炮手 TR 炮弹与炮筒尾焰；药炮手为责任人（所有者 2026-10-03）。
            entry("sparkdlc:potion_shell", EXPLOSION),
            entry("sparkdlc:potion_backblast", EXPLOSION),
            // The Incendiary Grenade (2026-12-08): a thrown grenade, grouped with Wathe's grenade.
            // 燃烧弹（2026-12-08）：投掷的手雷，与 Wathe 手雷同组。
            entry("sparkdlc:incendiary_grenade", EXPLOSION),
            entry("wathe:poison", POISON),
            entry("sparkdlc:tofana_elixir", POISON),
            entry("wathe:fell_out_of_train", ACCIDENT),
            entry("wathe:drowned", ACCIDENT),
            entry("wathe:vanilla_death", ACCIDENT),
            entry("wathe:escaped", ACCIDENT),
            entry("wathe:mental_breakdown", MENTAL),
            entry("sparkdlc:pierced_by_ray", SUPERNATURAL),
            entry("sparkdlc:bell_toll", SUPERNATURAL),
            entry("sparkdlc:time_stolen", SUPERNATURAL),
            entry("sparkdlc:factor_backlash", SUPERNATURAL),
            // 夏目安安's Book Fangs (2026-12-04): conjured books bite the legs, a health-mode kill credited to her.
            // 夏目安安的书页尖牙（2026-12-04）：召唤的书本咬伤腿脚，血量模式下的击杀记在她名下。
            entry("sparkdlc:natsume_book_fangs", SUPERNATURAL),
            // Swapper crushed by a Rift Gate: forced, terminal and killer-less, so a correct guess reveals no killer.
            // 交换者被裂隙门夹死：强制、终结且无凶手，猜中时揭示「无人行凶」。
            entry("sparkdlc:portal_crushed", SUPERNATURAL),
            entry("noellesroles:voodoo", SUPERNATURAL),
            entry("noellesroles:assassinated", SUPERNATURAL),
            entry("noellesroles:digested", SUPERNATURAL),
            // A Vulture ate a feigning Fiend's fake corpse (2026-10-16); grouped with the Taotie's digestion.
            // 秃鹫吃掉假死魔人的假尸体（2026-10-16）；与饕餮消化同组。
            entry("sparkdlc:fiend_devoured", SUPERNATURAL),
            // Charon (PR #202, owner 2026-11-09): all three reasons are supernatural. A lapsed pardon window replaying a
            // kill whose own reason was unknown; a Vulture eating a gaze-feign fake corpse (grouped like fiend_devoured);
            // a lost Soul Moment (the Charon dies with his last Lost Soul, or the souls die with their Charon).
            // 卡戎（PR #202，所有者 2026-11-09）：三个死因均为超自然。宽恕窗口过期后重放原死因未知的击杀；秃鹫吃掉「瞥视」假死的
            // 假尸体（与 fiend_devoured 同组）；亡魂时刻失败（卡戎随最后一名迷失的灵魂而亡，或灵魂随其卡戎而亡）。
            entry("sparkdlc:pardon_expired", SUPERNATURAL),
            entry("sparkdlc:ferryman_feign", SUPERNATURAL),
            entry("sparkdlc:ferryman_moment_lost", SUPERNATURAL),
            // The Apprentice Wand's Fireball and Fire field (2026-12-08): spells, grouped with the other magic kills.
            // 见习法杖的火球术与火焰域（2026-12-08）：法术，与其他魔法击杀同组。
            entry("sparkdlc:apprentice_fireball", SUPERNATURAL),
            entry("sparkdlc:apprentice_fire_field", SUPERNATURAL),
            entry("wathe:shot_innocent", PENALTY),
            entry("noellesroles:assassin_misfire", PENALTY),
            entry("noellesroles:jester_timeout", PENALTY),
            entry("noellesroles:commander_suicide", PENALTY),
            entry("noellesroles:bodyguard_sacrifice", PENALTY),
            entry("sparkdlc:self_realization", PENALTY),
            // Rival Blades out-of-combat drain (2026-12-08): the duel's own rule kills a duellist who stops fighting.
            // 对立双刃脱战惩罚（2026-12-08）：决斗自身规则处死停止战斗的决斗者。
            entry("sparkdlc:rival_out_of_combat", PENALTY),
            // Lone Walker Moment timeout (2026-12-08): the Moment's own rule kills the Lone Walker, like the Jester's
            // timeout. / 孤行者时刻超时（2026-12-08）：时刻自身规则处死孤行者，与小丑超时一样。
            entry("sparkdlc:lone_walker_timeout", PENALTY),
            // Cat Killer expiry (2026-12-09): the role's own timer runs out, grouped with the Jester's timeout.
            // 猫娘杀手到期（2026-12-09）：职业自身的计时结束，与小丑超时同组。
            entry("sparkdlc:cat_killer_expired", PENALTY),
            entry("sparkdlc:remilia_servant_expired", PENALTY),
            // The Sack Ghost (2026-12-09): the soul devour, the Parasite's execution and the realm's verdict are all
            // deaths by a ghost's power.
            // 布袋鬼（2026-12-09）：魂噬、寄生处决与里世界判死都是死于鬼的力量。
            entry("sparkdlc:soul_devour", SUPERNATURAL),
            entry("sparkdlc:sack_ghost_parasite", SUPERNATURAL),
            entry("sparkdlc:sack_ghost_condemned", SUPERNATURAL),
            // Barbarian berserk end (2026-12-09): the role's own form runs out, grouped with the Cat Killer's expiry.
            // 野人魔了形态结束（2026-12-09）：职业自身的形态到时，与猫娘杀手到期同组。
            entry("sparkdlc:barbarian_berserk_end", PENALTY),
            // Dio (2026-12-09): burning in daylight is a death by what he is; the Final Carnival running out is the
            // role's own time limit, grouped with the Barbarian's.
            // 迪奥（2026-12-09）：在日光下燃烧是死于他自身的本质；最后的狂欢到时是职业自身的时限，与野人的同组。
            entry("sparkdlc:dio_sunlight", SUPERNATURAL),
            entry("sparkdlc:dio_final_carnival_end", PENALTY),
            // The Pathogen Moment's virus detonation (2026-12-13): a death by the disease, grouped as supernatural.
            // 病原时刻的引爆病毒（2026-12-13）：死于病毒，归为超自然。
            entry("sparkdlc:pathogen_detonation", SUPERNATURAL),
            // Knight rule deaths (self-execution, lost duel, pushing a good player off) are penalties like Wathe's
            // shot_innocent.
            // 骑士规则死亡（自裁、决斗失败、推好人下车）与 Wathe 的 shot_innocent 一样属于惩罚。
            entry("sparkdlc:duel_suicide", PENALTY),
            entry("sparkdlc:duel_failed", PENALTY),
            // A third party attacking a duelist: punished like the other duel-rule deaths.
            // 第三人攻击决斗者：与其他决斗规则死亡一样属于惩罚。
            entry("sparkdlc:duel_interference", PENALTY),
            // The Knight dying because a good player killed his duel target: a duel-rule death too.
            // 好人杀死骑士的决斗目标导致骑士死亡：同样属于决斗规则死亡。
            entry("sparkdlc:duel_target_stolen", PENALTY),
            entry("sparkdlc:cerebellum", PENALTY),
            // Bled out in body-health mode: its own group, 失血而死 (owner 2026-12-01).
            // 部位血量模式下失血而死：自成一组「失血而死」（所有者 2026-12-01）。
            entry("sparkdlc:bleed_out", BLEED_OUT)
    );

    private final String id = name().toLowerCase(Locale.ROOT);

    public String id() {
        return id;
    }

    public String translationKey() {
        return "gui.sparkdlc.prophecy.cause." + id;
    }

    public static ProphetDeathCauseGroup classify(@Nullable Identifier deathReason) {
        return deathReason == null ? OTHER : BY_REASON.getOrDefault(deathReason, OTHER);
    }

    public static Optional<ProphetDeathCauseGroup> byId(@Nullable String id) {
        if (id == null) {
            return Optional.empty();
        }
        for (ProphetDeathCauseGroup group : values()) {
            if (group.id.equals(id)) {
                return Optional.of(group);
            }
        }
        return Optional.empty();
    }

    private static Map.Entry<Identifier, ProphetDeathCauseGroup> entry(String reason, ProphetDeathCauseGroup group) {
        return Map.entry(Identifier.of(reason), group);
    }
}
