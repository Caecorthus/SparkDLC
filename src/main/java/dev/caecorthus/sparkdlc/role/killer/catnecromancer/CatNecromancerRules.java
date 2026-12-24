/*
 * Derived from StarRailExpress BounsRoles, RevivalSelectionHandler and RoleShopHandler at commit
 * eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Cat Necromancer (猫娘召唤师) rules (owner 2026-12-09), a crossover killer adapted from StarRailExpress's
 * {@code cat_necromancer}: right-clicking a player corpse raises its owner as a Cat Killer
 * ({@code role.killer.catkiller}), who starts the psycho mode at once and dies when it ends. Its base shop keeps
 * only the lockpick. Every number of the role lives here; safe on both sides.
 * 猫娘召唤师规则（所有者 2026-12-09），改编自 StarRailExpress 的 {@code cat_necromancer} 的联动杀手：右键玩家尸体，把尸体主人
 * 复活为猫娘杀手（{@code role.killer.catkiller}），猫娘杀手立即进入狂暴，狂暴结束即死亡。基础商店只保留开锁器。职业的全部数值都在
 * 这里；两端可用。
 */
public final class CatNecromancerRules {
    public static final Identifier ROLE_ID = SparkDLC.id("cat_necromancer");
    /**
     * StarRailExpress's own pink (255, 174, 201) = #FFAEC9; a crossover role keeps its StarRailExpress colour
     * (owner 2026-12-08), so the ΔE00 ≥ 10 rule does not apply.
     * StarRailExpress 原版粉色 (255, 174, 201) = #FFAEC9；联动职业保留残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xFFAEC9;
    /** Drawn only from 12 players up (StarRailExpress {@code setDefaultEnableNeededPlayerCount(12)}). / 12 人起才抽取。 */
    public static final int MIN_PLAYERS = 12;
    /** 120 s after a revival that happened (StarRailExpress {@code 120 * 20}). / 一次成功复活后 120 秒。 */
    public static final int REVIVE_COOLDOWN_TICKS = 120 * 20;
    /** Bare shop-entry id of its lockpick row. / 其开锁器条目的商店 id（不带命名空间）。 */
    public static final String LOCKPICK_ENTRY_ID = "sparkdlc_cat_necromancer_lockpick";
    /**
     * Owner 2026-12-11: a Cat Necromancer holding Conscience buys each revival in her shop instead of drawing on the
     * shared pool. Bare shop-entry id of that row and its price.
     * 所有者 2026-12-11：持有善良的猫娘召唤师在商店里购买每一次复活，而不是使用共用的复活池。该条目的商店 id（不带命名空间）与价格。
     */
    public static final String CONSCIENCE_REVIVE_ENTRY_ID = "sparkdlc_cat_necromancer_revive";
    public static final int CONSCIENCE_REVIVE_PRICE = 75;
    /**
     * Forced-cooldown store id of the revival ({@code cooldown.provider.RoleForcedCooldowns}); not saved, not on the
     * wire. / 复活的强制冷却存储 id（{@code cooldown.provider.RoleForcedCooldowns}）；不保存，也不上线路。
     */
    public static final Identifier REVIVE_SKILL_ID = SparkDLC.id("cat_necromancer_revive");
    /**
     * Replay: the global line "the Necromancer raised the dead" and the cause of the dead's role change; stable replay
     * contract. / 回放：全局记录“召唤师复活了死者”，以及死者身份变化的原因；稳定回放契约。
     */
    public static final Identifier REVIVED_EVENT = SparkDLC.id("cat_necromancer_revived");

    private CatNecromancerRules() {
    }

    public static boolean isCatNecromancerId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isCatNecromancer(@Nullable Role role) {
        return role != null && isCatNecromancerId(role.identifier());
    }

    /**
     * "Killer side" for the pool and the killer slot: a role that may use Wathe's killer features
     * ({@code Role.canUseKiller}), the same predicate Wathe counts the round's starting killers with
     * ({@code GameWorldComponent.getStartingKillerCount}) and StarRailExpress's {@code canUseKillerFeatures}. Read from the
     * raw role, never a disguise; the player form {@link #isKillerSide(Role, boolean)} also applies Conscience.
     * 复活池与杀手名额所说的“杀手方”：可使用 Wathe 杀手功能的职业（{@code Role.canUseKiller}），与 Wathe 统计本局开局杀手数
     * （{@code GameWorldComponent.getStartingKillerCount}）以及 StarRailExpress 的 {@code canUseKillerFeatures} 所用的判定相同。
     * 读取真实职业，从不看伪装；针对玩家的 {@link #isKillerSide(Role, boolean)} 另外计入善良。
     */
    public static boolean isKillerSide(@Nullable Role role) {
        return role != null && role.canUseKiller();
    }

    /**
     * {@link #isKillerSide(Role)} for a player: a player holding Conscience is on the good side, so a Conscience Cat
     * Killer (or Necromancer) neither feeds the pool by dying nor takes a killer slot while alive (owner 2026-12-11:
     * "善良猫娘杀手算好人阵营的"). Impostor deaths also feed the pool, but Wathe counts no opening slot for them.
     * 针对玩家的 {@link #isKillerSide(Role)}：持有善良的玩家属于好人阵营，因此善良猫娘杀手（或召唤师）死亡不增加复活池，存活时也不占
     * 杀手名额（所有者 2026-12-11：“善良猫娘杀手算好人阵营的”）。内鬼死亡也增加复活池，但 Wathe 开局不为内鬼计入名额。
     */
    public static boolean isKillerSide(@Nullable Role role, boolean conscience) {
        return !conscience && isKillerSide(role);
    }

    /**
     * A revival may add a killer only while fewer killer-side players are alive than the round started with
     * (StarRailExpress {@code hasKillerSlot}). / 只有存活的杀手方玩家少于本局开局杀手数时，复活才能再添一名杀手。
     */
    public static boolean hasKillerSlot(int livingKillerSide, int startingKillers) {
        return livingKillerSide < startingKillers;
    }

    /**
     * The killer slot for a Cat Necromancer: one holding Conscience is on the good side and may revive at any time
     * (owner 2026-12-11), otherwise {@link #hasKillerSlot(int, int)}.
     * 猫娘召唤师的杀手名额：持有善良者属于好人阵营，任何时候都可以复活（所有者 2026-12-11）；否则按 {@link #hasKillerSlot(int, int)}。
     */
    public static boolean hasKillerSlot(boolean conscience, int livingKillerSide, int startingKillers) {
        return conscience || hasKillerSlot(livingKillerSide, startingKillers);
    }

    /**
     * Revivals a Cat Necromancer may use: the ones she bought when she holds Conscience (owner 2026-12-11), else the
     * round's shared pool.
     * 猫娘召唤师可用的复活次数：持有善良时为她自己买下的次数（所有者 2026-12-11），否则为本局共用的复活池。
     */
    public static int availableRevives(boolean conscience, int sharedPool, int bought) {
        return conscience ? bought : sharedPool;
    }

    /** What a Cat Necromancer's click on a corpse leads to. / 猫娘召唤师点击尸体的结果。 */
    public enum ReviveVerdict {
        /** Not hers to answer: the click goes on to everything else. / 与她无关：点击继续交给其他交互。 */
        PASS,
        COOLING_DOWN,
        NO_REVIVES,
        NO_KILLER_SLOT,
        FEARED,
        /** One generic line for every unusable corpse, so nothing is told about its owner. / 所有不能用的尸体共用一句，不透露尸体主人的任何信息。 */
        INVALID_BODY,
        OFFER
    }

    /**
     * The revival's gates, in order. First the user: a real Cat Necromancer in an ACTIVE round, a living participant,
     * not swallowed by a Taotie, not stunned by a Control Expert, not role-skill-blocked by a trait (otherwise the click
     * is not hers: PASS, silently, as for the Maid Sakuya's time stop). Then her own state, each with its line: the 120 s
     * cooldown, the shared pool, the killer slot, then Fear. The corpse comes last, so a refusal never depends on whose
     * body it is unless everything else would have worked. The locks the default phase of {@code UseEntityCallback}
     * applies (opening safe time, hypnosis, Rift Gate, Kidnapper control, Knight duel seal, Taotie daze) have already
     * refused a locked player's click before this is asked.
     * 复活的门槛，按顺序。先看使用者：ACTIVE 回合中的真实猫娘召唤师、在局存活、未被饕餮吞下、未被控场专家眩晕、未被词条封锁职业
     * 技能（否则这次点击与她无关：静默 PASS，与女仆长咲夜的时停相同）。然后是她自身的状态，各有提示：120 秒冷却、共用的复活池、
     * 杀手名额，然后是恐惧。尸体最后检查，因此只有其他一切都本可成功时，拒绝才取决于这是谁的尸体。{@code UseEntityCallback} 默认
     * 阶段的锁定（开局安全时间、催眠、裂隙门、绑匪控制、骑士决斗封印、饕餮眩晕）在询问这里之前就已拒绝被锁定玩家的点击。
     */
    public static ReviveVerdict reviveVerdict(boolean catNecromancer, boolean roundActive, boolean livingParticipant,
                                              boolean swallowed, boolean stunned, boolean roleSkillBlocked,
                                              boolean ready, int revivesAvailable, boolean killerSlot,
                                              boolean feared, boolean revivableBody) {
        if (!catNecromancer || !roundActive || !livingParticipant || swallowed || stunned || roleSkillBlocked) {
            return ReviveVerdict.PASS;
        }
        if (!ready) {
            return ReviveVerdict.COOLING_DOWN;
        }
        if (revivesAvailable <= 0) {
            return ReviveVerdict.NO_REVIVES;
        }
        if (!killerSlot) {
            return ReviveVerdict.NO_KILLER_SLOT;
        }
        if (feared) {
            return ReviveVerdict.FEARED;
        }
        return revivableBody ? ReviveVerdict.OFFER : ReviveVerdict.INVALID_BODY;
    }

    /**
     * The corpse, as for the T-Virus ({@code PathogenRules.reviveVerdict}): a real (no feigned death), visible (not
     * hidden by a Scavenger), newest corpse of an online player in the same world who is in this round, dead,
     * spectating (an active Wraith is dead but not spectating) and not the user, and whose death no Last Stand owns.
     * 尸体条件与 T病毒相同（{@code PathogenRules.reviveVerdict}）：同一世界中在线、属于本局、已死亡、处于旁观（活跃冤魂虽已死亡但
     * 不在旁观）且不是使用者本人的玩家的真实（不是假死）、可见（未被清道夫藏起）、最新的尸体，且其死亡未被背水一战接管。
     */
    public static boolean revivableBody(boolean ownerOnline, boolean ownerInRound, boolean ownerDead,
                                        boolean ownerSpectating, boolean ownerIsUser, boolean newestBody,
                                        boolean fakeBody, boolean hiddenBody, boolean lastStandOwnsDeath) {
        return ownerOnline && ownerInRound && ownerDead && ownerSpectating && !ownerIsUser && newestBody
                && !fakeBody && !hiddenBody && !lastStandOwnsDeath;
    }

    /**
     * The ready tick after a revival at {@code now}: the full cooldown, never earlier than a forced ready tick.
     * 在 {@code now} 复活之后的就绪刻：完整冷却，绝不早于强制冷却设定的就绪刻。
     */
    public static long readyTickAfterRevive(long now, long currentReadyTick) {
        return Math.max(currentReadyTick, now + REVIVE_COOLDOWN_TICKS);
    }
}
