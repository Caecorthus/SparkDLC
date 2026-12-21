/*
 * Derived from StarRailExpress THRedHouseRoles, THRemiliaRole and TouhouHandlers at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Remilia (蕾米莉亚, StarRailExpress's 吸血鬼大小姐 {@code th_redhouse:remilia}) rules (owner 2026-12-09), a crossover
 * killer: right-clicking a corpse changes its death cause; a player she kills comes back as her servant
 * ({@code role.killer.remiliaservant}) while the 120 s conversion cooldown is not running; a Devil's Sister
 * ({@code role.neutral.furandoru}) within 5 blocks is outlined for her in that role's colour. StarRailExpress's
 * Patchouli is not ported, so her part of the passive is dropped. Every number of the role lives here; safe on both
 * sides.
 * 蕾米莉亚（残月的吸血鬼大小姐 {@code th_redhouse:remilia}）规则（所有者 2026-12-09），联动杀手：右键尸体可更改其死因；转换冷却
 * （120 秒）未在进行时，被她杀死的玩家会作为她的仆从（{@code role.killer.remiliaservant}）回来；身旁 5 格内的恶魔之妹
 * （{@code role.neutral.furandoru}）会以该身份的颜色为她高亮。残月的帕秋莉没有联动，因此被动中关于她的部分删去。职业的全部数值都
 * 在这里；两端可用。
 */
public final class RemiliaRules {
    public static final Identifier ROLE_ID = SparkDLC.id("remilia");
    /**
     * StarRailExpress's own colour (113, 98, 121) = #716279; a crossover role keeps its StarRailExpress colour (owner
     * 2026-12-08), so the ΔE00 ≥ 10 rule does not apply.
     * StarRailExpress 原版颜色 (113, 98, 121) = #716279；联动职业保留残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0x716279;
    /** Drawn only from 12 players up, like the Cat Necromancer (lead's call). / 12 人起才抽取，与猫娘召唤师相同（负责人的决定）。 */
    public static final int MIN_PLAYERS = 12;
    /** 120 s after a kill that made a servant (owner text, StarRailExpress {@code 20 * 120}). / 一次产生仆从的击杀后 120 秒。 */
    public static final int CONVERT_COOLDOWN_TICKS = 120 * 20;
    /**
     * The killed player stands up as a servant 30 s after the kill (StarRailExpress {@code triggerDeath(30 * 20)}).
     * 被杀的玩家在击杀 30 秒后作为仆从站起来（StarRailExpress {@code triggerDeath(30 * 20)}）。
     */
    public static final int SERVANT_RISE_DELAY_TICKS = 30 * 20;
    /**
     * A dead player who holds another revival's open question when their time comes is asked again this much later
     * (that question closes within 15 s by itself): Remilia's spent cooldown is not lost to someone else's offer.
     * 时刻已到的死者若正持有另一种复活的未答邀请，则过这么久再问一次（那份邀请最多 15 秒自行关闭）：蕾米莉亚已花掉的冷却不会被别人
     * 的邀请吃掉。
     */
    public static final int SERVANT_RISE_RETRY_TICKS = 20;
    /**
     * Shortest time between two death-cause changes by one Remilia: a held right click repeats every few ticks and
     * must not reroll the corpse and fill the replay each time. Not a cooldown the player sees.
     * 同一名蕾米莉亚两次更改死因之间的最短间隔：按住右键每隔几刻就重复一次，不能每次都重掷死因并写满回放。不是玩家看得见的冷却。
     */
    public static final int DEATH_CAUSE_CLICK_GAP_TICKS = 20;
    /** She sees a Devil's Sister outlined within this many blocks (owner text). / 她能看到这么多格内的恶魔之妹高亮。 */
    public static final double SISTER_SIGHT_RANGE = 5.0D;
    /**
     * Forced-cooldown store id of the conversion ({@code cooldown.provider.RoleForcedCooldowns}); not saved, not on the
     * wire. / 转换的强制冷却存储 id（{@code cooldown.provider.RoleForcedCooldowns}）；不保存，也不上线路。
     */
    public static final Identifier CONVERT_SKILL_ID = SparkDLC.id("remilia_convert");
    /**
     * Replay: the global line "Remilia made a servant" and the cause of the dead's role change; stable replay
     * contract. / 回放：全局记录“蕾米莉亚转换了一名仆从”，以及死者身份变化的原因；稳定回放契约。
     */
    public static final Identifier CONVERTED_EVENT = SparkDLC.id("remilia_converted");
    /** Replay: the global line "Remilia changed a corpse's death cause". / 回放：全局记录“蕾米莉亚更改了一具尸体的死因”。 */
    public static final Identifier DEATH_CAUSE_CHANGED_EVENT = SparkDLC.id("remilia_death_cause_changed");
    /**
     * StarRailExpress's psycho skin {@code textures/entity/custom_psycho/remilia.png}, copied to the same path under
     * {@code sparkdlc}. / StarRailExpress 的狂暴皮肤，复制到 {@code sparkdlc} 下同一路径。
     */
    public static final Identifier PSYCHO_SKIN = SparkDLC.id("textures/entity/custom_psycho/remilia.png");

    /**
     * The causes a corpse she touched may show instead of its own: Wathe's deaths that leave a body where it fell
     * (StarRailExpress draws from every death reason of its Wathe fork; here only what a body on the train sensibly
     * shows, so not a fall from the train, a disconnect or a role's own rule death). Order is part of nothing.
     * 她碰过的尸体可以改为显示的死因：会在原地留下尸体的 Wathe 死因（StarRailExpress 从其 Wathe 分支的全部死因中抽取；这里只取
     * 列车上的尸体合理会显示的，因此不含坠车、断线或职业自身规则造成的死亡）。顺序没有任何含义。
     */
    public static final List<Identifier> DEATH_CAUSES = List.of(
            Identifier.of("wathe", "knife_stab"),
            Identifier.of("wathe", "gun_shot"),
            Identifier.of("wathe", "bat_hit"),
            Identifier.of("wathe", "grenade"),
            Identifier.of("wathe", "poison"),
            Identifier.of("wathe", "mental_breakdown")
    );

    private RemiliaRules() {
    }

    /** What Remilia's empty-handed click on a corpse leads to. / 蕾米莉亚空手点击尸体的结果。 */
    public enum CorpseClick {
        /** Not hers to answer: the click goes on to everything else. / 与她无关：点击继续交给其他交互。 */
        PASS,
        FEARED,
        CHANGE
    }

    /**
     * The gates of the death-cause change, in order, the Cat Necromancer's shape: a real Remilia in an ACTIVE round, a
     * living participant, not swallowed by a Taotie, not stunned by a Control Expert, not role-skill-blocked by a
     * trait, and a corpse the Scavenger has not hidden (otherwise the click is not hers: PASS, silently, so a hidden
     * corpse is never given away); then Fear. There is no cooldown the player sees (only the
     * {@link #DEATH_CAUSE_CLICK_GAP_TICKS} between two changes, kept by the service) and nothing about the corpse's
     * owner is asked: any
     * corpse she can see changes, a feigned one included, so the answer never tells a real corpse from a fake one.
     * 更改死因的门槛，按顺序，写法与猫娘召唤师相同：ACTIVE 回合中的真实蕾米莉亚、在局存活、未被饕餮吞下、未被控场专家眩晕、未被
     * 词条封锁职业技能，且尸体未被清道夫藏起（否则这次点击与她无关：静默 PASS，因此绝不暴露被藏起的尸体）；然后是恐惧。没有玩家看得见的冷却（只有服务层保持的两次更改之间的 {@link #DEATH_CAUSE_CLICK_GAP_TICKS}），
     * 也不询问尸体主人的任何情况：她看得见的任何尸体都会改变，包括假死的尸体，因此结果绝不会区分真假尸体。
     */
    public static CorpseClick corpseClick(boolean remilia, boolean roundActive, boolean livingParticipant,
                                          boolean swallowed, boolean stunned, boolean roleSkillBlocked,
                                          boolean hiddenBody, boolean feared) {
        if (!remilia || !roundActive || !livingParticipant || swallowed || stunned || roleSkillBlocked || hiddenBody) {
            return CorpseClick.PASS;
        }
        return feared ? CorpseClick.FEARED : CorpseClick.CHANGE;
    }

    /**
     * A random cause of {@link #DEATH_CAUSES} that is not {@code current} (StarRailExpress
     * {@code getRandomDeathReason}, which could also draw the same one again).
     * {@link #DEATH_CAUSES} 中不同于 {@code current} 的一个随机死因（StarRailExpress {@code getRandomDeathReason}，它还可能抽回
     * 同一个）。
     */
    public static Identifier changedDeathCause(@Nullable Identifier current, RandomGenerator random) {
        List<Identifier> others = new ArrayList<>(DEATH_CAUSES);
        others.remove(current);
        return others.get(random.nextInt(others.size()));
    }

    /**
     * Whether a death makes a servant: the round is ACTIVE, the player who answers for it (the death's cause, so a
     * bleed-out counts for whoever wounded) is a Remilia by her real role, alive or dead, and not the victim, the
     * victim is really dead, her conversion is ready, and no other mechanism owns the victim after death
     * ({@link #ownedElsewhere}). When it does not, nothing is spent.
     * 一次死亡是否产生仆从：回合为 ACTIVE；为之负责的玩家（按死因判定，因此流血致死算在造成伤口的人名下）的真实职业是蕾米莉亚，
     * 不论其是否存活，且不是受害者本人；受害者确实已死亡；她的转换已就绪；并且没有其他机制在受害者死后接管他
     * （{@link #ownedElsewhere}）。不满足时不花费任何东西。
     */
    public static boolean converts(boolean roundActive, boolean attackerIsRemilia, boolean attackerIsVictim,
                                   boolean victimDead, boolean ready, boolean ownedElsewhere) {
        return roundActive && attackerIsRemilia && !attackerIsVictim && victimDead && ready && !ownedElsewhere;
    }

    /**
     * A victim another mechanism owns after death is never converted: a Lone Walker, a Refugee queued for the Lone
     * Walker revival, a Cat Killer, a servant, Wathe's Loose End (StarRailExpress excludes it, with its Doomed Sinner,
     * which SparkDLC does not have) and a death Last Stand has taken.
     * 死后由其他机制接管的受害者永不转换：孤行者、已为孤行者复活排队的难民、猫娘杀手、仆从、Wathe 的 Loose End（StarRailExpress
     * 将其与 SparkDLC 没有的带罪者一并排除），以及被背水一战接管的死亡。
     */
    public static boolean ownedElsewhere(boolean loneWalker, boolean refugeeQueued, boolean catKiller, boolean servant,
                                         boolean looseEnd, boolean lastStandOwnsDeath) {
        return loneWalker || refugeeQueued || catKiller || servant || looseEnd || lastStandOwnsDeath;
    }

    /**
     * Owner 2026-12-15: a Remilia holding Conscience makes servants only of players outside the killer faction, as it
     * stands after Conscience and Impostor; without Conscience nobody is spared.
     * 所有者 2026-12-15：持有善良的蕾米莉亚只能把非杀手阵营的玩家变成仆从，阵营按善良与内鬼翻转之后计算；没有善良时不排除任何人。
     */
    public static boolean sparesKiller(boolean conscience, boolean victimKillerFaction) {
        return conscience && victimKillerFaction;
    }

    /**
     * Owner 2026-12-16 ("无法听到死亡频道的语音"): a marked player who has not answered hears no dead player. The dead
     * channel is the spectators' voice group and anything else a speaker who is not playing and alive says; a living
     * player talking near the corpse is still heard, as by any dead spectator.
     * 所有者 2026-12-16（“无法听到死亡频道的语音”）：被标记且尚未答复的玩家听不到任何死者说话。死亡频道即旁观者语音群组，以及
     * 不在局中存活的说话者发出的其他任何语音；尸体附近存活玩家的说话仍听得到，与任何死亡旁观者一样。
     */
    public static boolean heldCannotHear(boolean held, boolean groupVoice, boolean speakerPlayingAndAlive) {
        return held && (groupVoice || !speakerPlayingAndAlive);
    }

    /**
     * The ready tick after a kill at {@code now} that made a servant: the full cooldown, never earlier than a forced
     * ready tick. / 在 {@code now} 产生仆从的击杀之后的就绪刻：完整冷却，绝不早于强制冷却设定的就绪刻。
     */
    public static long readyTickAfterConversion(long now, long currentReadyTick) {
        return Math.max(currentReadyTick, now + CONVERT_COOLDOWN_TICKS);
    }

    /** The tick the victim of a kill at {@code now} may stand up. / 在 {@code now} 被杀的受害者可以站起的时刻。 */
    public static long riseTick(long now) {
        return now + SERVANT_RISE_DELAY_TICKS;
    }

    public static boolean isRemiliaId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isRemilia(@Nullable Role role) {
        return role != null && isRemiliaId(role.identifier());
    }
}
