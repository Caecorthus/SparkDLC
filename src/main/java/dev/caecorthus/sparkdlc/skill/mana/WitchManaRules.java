package dev.caecorthus.sparkdlc.skill.mana;

import dev.caecorthus.sparkdlc.role.civilian.emma.EmmaRules;
import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaRules;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryRules;
import dev.caecorthus.sparkdlc.role.killer.hiro.HiroRules;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssListenerRules;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.RiftwalkerRules;
import dev.doctor4t.wathe.api.Role;

/**
 * Pure mana economy rules for the mana-bearing roles: the three witches, Emma, the Abyss Listener and the
 * Riftwalker (which use the Grand Witch's economy, Abyss Listener D11 and Riftwalker D7), the Witch Maiden (crimson
 * skull mana, 2026-10-20), Tono Hanna (PR #212, owner 2026-11-11), 橘雪莉 (PR #206: 1 mana per 5 s up to the
 * default cap, +10 per task, for her own Mighty Force), 二阶堂希罗 (死亡回归 mana on the Witch Maiden's exact
 * numbers, owner 2026-11-11), 夏目安安 (Book Fangs mana on the same Witch Maiden numbers, owner 2026-12-04), and
 * 泽渡可可 (PR #223: the Murderous Witch's natural regeneration, 1 mana per 2 s up to 150, owner 2026-11-13; +20 per
 * task and no kill reward, owner 2026-12-04).
 * <p>Hanna only borrows the pool for her float: {@link #initialMana} gives her 40 at deal time, {@link #taskReward}
 * 20 per task, and she has no natural regeneration and no kill reward. Being a mana role grants no witch skill and no
 * place in the witch skill panel; neither she, 橘雪莉, 二阶堂希罗, 夏目安安 nor 泽渡可可 is ever a Witch-skill role.
 * 魔力角色的纯规则集中在这里（三位魔女、艾玛，沿用大魔女魔力机制的聆渊者与隙行者，聆渊者 D11、隙行者 D7，赤首魔力的巫女，
 * 远野汉娜（PR #212、所有者 2026-11-11），橘雪莉（PR #206：每 5 秒 1 点、不超过默认上限，每任务 +10，用于她自己的巨力），
 * 二阶堂希罗（死亡回归，数值与巫女完全相同，所有者 2026-11-11），夏目安安（书页尖牙，数值同样与巫女相同，所有者 2026-12-04），
 * 以及泽渡可可（PR #223：自然恢复与杀意魔女相同，每 2 秒 1 点、上限 150，所有者 2026-11-13；每任务 +20、没有击杀奖励，
 * 所有者 2026-12-04）），避免事件、组件和 HUD 各写一份判断。
 * <p>汉娜只是借用魔力池来浮游：{@link #initialMana} 在发牌时给她 40，{@link #taskReward} 每个任务 20，没有自然回复，也没有
 * 击杀奖励。成为魔力角色不代表获得魔女技能，也不进入魔女技能面板；她、橘雪莉、二阶堂希罗、夏目安安与泽渡可可都从来不是魔女技能职业。
 */
public final class WitchManaRules {
    public static final int INITIAL_MANA = 0;
    public static final int REGENERATION_INTERVAL_TICKS = 40;

    private static final int DEFAULT_NATURAL_CAP = 100;
    private static final int GRAND_WITCH_REGENERATION_INTERVAL_TICKS = 20;
    private static final int APPRENTICE_REGENERATION_INTERVAL_TICKS = 60;
    // A graduated Apprentice (2 tasks): cap 150, 1 mana per 2 s (owner 2026-10-06 D2).
    // 出师后的预备魔女（2 个任务）：上限 150，每 2 秒 1 点（所有者 2026-10-06 D2）。
    private static final int GRADUATED_APPRENTICE_REGENERATION_INTERVAL_TICKS = 40;
    private static final int GRADUATED_APPRENTICE_NATURAL_CAP = 150;
    private static final int GRAND_WITCH_NATURAL_CAP = 300;
    private static final int MURDEROUS_WITCH_NATURAL_CAP = 150;
    // Witch Maiden: mana from round start, 1 per second, natural cap 250, for the crimson skull (owner 2026-10-20 Q8).
    // 巫女：开局即有魔力，每秒 1 点，自然上限 250，用于赤色凋灵之首（所有者 2026-10-20 Q8）。
    // 二阶堂希罗 (owner 2026-11-11) shares these exact numbers: from round start, 1 per second, natural cap 250, no
    // task reward; her mana pays for 死亡回归 (and the Fire Poker's debuff branch, like any mana holder). Her kill mana
    // (owner 2026-12-14) is paid by her own feature, HiroKillMana, not by killReward below.
    // 二阶堂希罗（所有者 2026-11-11）沿用完全相同的数值：开局即有、每秒 1 点、自然上限 250、无任务奖励；魔力用于死亡回归
    // （以及与任何魔力持有者相同的烧火棍减益分支）。她的击杀魔力（所有者 2026-12-14）由她自己的功能 HiroKillMana 结算，
    // 不经下面的 killReward。
    // 夏目安安 (owner 2026-12-04) shares them too: 0 at role assignment, 1 per second, natural cap 250, no kill or task
    // rewards; her mana pays for Book Fangs.
    // 夏目安安（所有者 2026-12-04）同样沿用：分配职业时为 0、每秒 1 点、自然上限 250、无击杀或任务奖励；魔力用于书页尖牙。
    private static final int WITCH_MAIDEN_NATURAL_CAP = 250;
    private static final int APPRENTICE_TASK_REWARD = 20;
    private static final int GENERIC_KILL_REWARD = 25;
    private static final int WITCH_KILL_REWARD = 50;
    private static final int GRAND_WITCH_GENERIC_KILL_REWARD = 50;
    private static final int GRAND_WITCH_WITCH_KILL_REWARD = 100;

    private WitchManaRules() {
    }

    public static boolean isManaRole(Role role) {
        return isWitchManaRole(role) || EmmaRules.isEmma(role) || AbyssListenerRules.isAbyssListener(role)
                || RiftwalkerRules.isRiftwalker(role) || KokoRules.isKoko(role)
                || WitchMaidenRules.isWitchMaiden(role)
                || HannaRules.isHanna(role)
                || SherryRules.isSherry(role)
                || HiroRules.isHiro(role)
                || NatsumeRules.isNatsume(role);
    }

    /**
     * Mana a role holds right after the deal: Hanna's 40, {@link #INITIAL_MANA} for everyone else.
     * 发牌后立即拥有的魔力：汉娜为 40，其余职业为 {@link #INITIAL_MANA}。
     */
    public static int initialMana(Role role) {
        return HannaRules.isHanna(role) ? HannaRules.INITIAL_MANA : INITIAL_MANA;
    }

    /**
     * Roles on the Grand Witch's own economy: 20-tick regeneration, natural cap 300, and kill rewards of 50 (generic)
     * or 100 (a witch-mana-role victim). The Abyss Listener (D11) and the Riftwalker (D7) join it, but never as a
     * victim class and never for the Grand-Witch-only accomplice-kill bonus (C6); the Apprentice, Murderous Witch and
     * Emma keep their own numbers.
     * 沿用大魔女魔力机制的职业：每 20 tick 自然恢复、自然上限 300、击杀奖励 50（普通）或 100（魔女魔力职业受害者）。
     * 聆渊者（D11）与隙行者（D7）加入其中，但既不作为受害者类别，也不获得仅属于大魔女的共犯击杀奖励（C6）；
     * 预备魔女、杀意魔女与艾玛保持各自数值。
     */
    public static boolean usesGrandWitchManaEconomy(Role role) {
        return role != null
                && (role == SparkDlcRoles.grandWitch() || AbyssListenerRules.isAbyssListener(role)
                || RiftwalkerRules.isRiftwalker(role));
    }

    private static boolean isWitchManaRole(Role role) {
        return role != null
                && (role == SparkDlcRoles.grandWitch()
                || role == SparkDlcRoles.apprenticeWitch()
                || role == SparkDlcRoles.murderousWitch());
    }

    /**
     * Every mana role except Hanna, whose pool only grows through tasks (owner 2026-11-11).
     * 除汉娜外的所有魔力角色；汉娜的魔力只靠任务增长（所有者 2026-11-11）。
     */
    public static boolean canRegenerateNaturally(Role role) {
        return isManaRole(role) && !HannaRules.isHanna(role);
    }

    public static int naturalCap(Role role) {
        if (usesGrandWitchManaEconomy(role)) {
            return GRAND_WITCH_NATURAL_CAP;
        }
        // 泽渡可可 (owner 2026-11-13): the Murderous Witch's natural regeneration, i.e. this cap and the default
        // 1 mana per 2 s below; nothing at the deal, no kill reward; her task reward is in taskReward.
        // 泽渡可可（所有者 2026-11-13）：自然恢复与杀意魔女相同，即此上限与下方默认的每 2 秒 1 点；开局为 0，没有击杀奖励；
        // 她的任务奖励见 taskReward。
        if (role == SparkDlcRoles.murderousWitch() || KokoRules.isKoko(role)) {
            return MURDEROUS_WITCH_NATURAL_CAP;
        }
        if (WitchMaidenRules.isWitchMaiden(role) || HiroRules.isHiro(role) || NatsumeRules.isNatsume(role)) {
            return WITCH_MAIDEN_NATURAL_CAP;
        }
        return isManaRole(role) ? DEFAULT_NATURAL_CAP : 0;
    }

    /** {@link #naturalCap(Role)} with the Apprentice's graduation applied. / 计入预备魔女出师状态的自然上限。 */
    public static int naturalCap(Role role, boolean graduatedApprentice) {
        if (graduatedApprentice && role == SparkDlcRoles.apprenticeWitch()) {
            return GRADUATED_APPRENTICE_NATURAL_CAP;
        }
        return naturalCap(role);
    }

    /** {@link #regenerationIntervalTicks(Role)} with the Apprentice's graduation applied. / 计入出师状态的恢复间隔。 */
    public static int regenerationIntervalTicks(Role role, boolean graduatedApprentice) {
        if (graduatedApprentice && role == SparkDlcRoles.apprenticeWitch()) {
            return GRADUATED_APPRENTICE_REGENERATION_INTERVAL_TICKS;
        }
        return regenerationIntervalTicks(role);
    }

    public static int regenerationIntervalTicks(Role role) {
        if (!canRegenerateNaturally(role)) {
            return 0;
        }
        if (usesGrandWitchManaEconomy(role) || EmmaRules.isEmma(role) || WitchMaidenRules.isWitchMaiden(role)
                || HiroRules.isHiro(role) || NatsumeRules.isNatsume(role)) {
            return GRAND_WITCH_REGENERATION_INTERVAL_TICKS;
        }
        if (role == SparkDlcRoles.apprenticeWitch()) {
            return APPRENTICE_REGENERATION_INTERVAL_TICKS;
        }
        if (SherryRules.isSherry(role)) {
            return SherryRules.MANA_REGENERATION_INTERVAL_TICKS;
        }
        return REGENERATION_INTERVAL_TICKS;
    }

    public static int taskReward(Role role) {
        if (HannaRules.isHanna(role)) {
            return HannaRules.TASK_MANA;
        }
        if (SherryRules.isSherry(role)) {
            return SherryRules.TASK_MANA;
        }
        // 泽渡可可 (owner 2026-12-04): +20 per (fake) task, like Hanna; it may exceed her natural cap, like every task
        // reward. / 泽渡可可（所有者 2026-12-04）：每个（假）任务 +20，与汉娜相同；与所有任务奖励一样可以超过自然上限。
        if (KokoRules.isKoko(role)) {
            return KokoRules.TASK_MANA;
        }
        return role == SparkDlcRoles.apprenticeWitch() || EmmaRules.isEmma(role) ? APPRENTICE_TASK_REWARD : 0;
    }

    public static int killReward(Role killerRole, Role victimRole) {
        if (usesGrandWitchManaEconomy(killerRole)) {
            return isWitchManaRole(victimRole)
                    ? GRAND_WITCH_WITCH_KILL_REWARD
                    : GRAND_WITCH_GENERIC_KILL_REWARD;
        }
        if (!isWitchManaRole(killerRole)) {
            return 0;
        }
        if (isWitchManaRole(victimRole)) {
            return WITCH_KILL_REWARD;
        }
        return killerRole == SparkDlcRoles.murderousWitch() ? GENERIC_KILL_REWARD : 0;
    }

    /**
     * Mana every living Grand Witch gains when any accomplice (plain or special) kills. Only Grand Witches receive it;
     * an accomplice with its own mana (the Abyss Listener, the Riftwalker) is paid separately through {@link #killReward}.
     * 任一共犯（普通或特殊）击杀时，每个存活的大魔女获得的魔力。仅大魔女获得；自身拥有魔力的共犯（聆渊者、隙行者）另经
     * {@link #killReward} 结算。
     */
    public static int grandWitchRewardForAccompliceKill(Role killerRole, Role victimRole) {
        if (!WitchFactionRules.isAccompliceLike(killerRole)) {
            return 0;
        }
        return killReward(SparkDlcRoles.grandWitch(), victimRole);
    }

    public static int applyNaturalRegeneration(int currentMana, Role role) {
        return applyNaturalRegeneration(currentMana, role, false);
    }

    public static int applyNaturalRegeneration(int currentMana, Role role, boolean graduatedApprentice) {
        if (!canRegenerateNaturally(role)) {
            return Math.max(0, currentMana);
        }
        int current = Math.max(0, currentMana);
        int cap = naturalCap(role, graduatedApprentice);
        return current >= cap ? current : Math.min(cap, current + 1);
    }
}
