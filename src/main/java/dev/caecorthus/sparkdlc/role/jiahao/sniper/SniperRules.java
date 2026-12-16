package dev.caecorthus.sparkdlc.role.jiahao.sniper;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Sniper contract: a Team Jiahao member that shares the Corrupt Cop, Insider and Sphinx Hao co-win
 * ({@code JiahaoTeamWinRules}), blocks killers and passengers while alive, starts with no money and earns the same task
 * pay as a civilian. A drawn or forced Sniper fills the partner seat beside the Corrupt Cop
 * ({@code JiahaoThirdFactionLineup}). Its one skill is lying prone on the skill key (owner 2026-12-16), the land-swim
 * crawl without a cooldown, a duration or a cost, and a kill made prone gives the Sniper away for
 * {@link #PRONE_KILL_GLOW_TICKS}; the rules of both are the four pure predicates below.
 * 狙击手契约：嘉豪阵营成员，与黑警、内应、狮身豪共同获胜（{@code JiahaoTeamWinRules}），存活时阻止杀手和乘客获胜；开局没有
 * 钱，任务收入与平民相同。自然抽到或强制指定的狙击手都占用阵容中黑警旁的同伴席位（{@code JiahaoThirdFactionLineup}）。
 * 唯一的技能是按技能键趴下（所有者 2026-12-16），即没有冷却、时长与消耗的陆泳；趴着击杀会让狙击手暴露
 * {@link #PRONE_KILL_GLOW_TICKS}。二者的规则是下方四个纯判定。
 */
public final class SniperRules {
    public static final Identifier ROLE_ID = SparkDLC.id("sniper");

    /** Pale US Army olive drab, picked to sit apart from the Corrupt Cop's navy and the Insider's mint.
     *  偏淡的二战美军橄榄绿，与黑警的深蓝、内应的薄荷青区分开。 */
    public static final int COLOR = 0xA5B382;

    public static final int INITIAL_MONEY = 0;
    public static final int TASK_MONEY_REWARD = 50;

    public static final int AMMO_PRICE = 25;
    public static final int CROWBAR_PRICE = 25;
    /** Crowbar purchases are capped at one per round; ammunition is not capped. / 撬棍每局限购一件，子弹不限量。 */
    public static final int CROWBAR_STOCK = 1;
    public static final String AMMO_ENTRY_ID = "sparkdlc_sniper_ammo";
    public static final String CROWBAR_ENTRY_ID = "sparkdlc_sniper_crowbar";

    /**
     * Glowing on a Sniper whose kill was made lying prone, owner 2026-12-16: "处于陆游状态的狙击手击杀玩家会给予自己3s
     * 发光，同时播放黑警的颗秒音效".
     * 趴着完成击杀的狙击手获得的发光时长，所有者 2026-12-16：「处于陆游状态的狙击手击杀玩家会给予自己3s发光，同时播放黑警的
     * 颗秒音效」。
     */
    public static final int PRONE_KILL_GLOW_TICKS = 3 * 20;

    private SniperRules() {
    }

    public static boolean isSniperRole(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * Whether a press of the skill key flips prone, either way (owner 2026-12-16: "狙击手现在可以使用技能键陆游（无限制，
     * 参考变形变尸体）"): no cooldown, no duration and no cost, only the locks every role skill has. A stun or a silence
     * refuses the key and leaves the Sniper as they lie.
     * 按一次技能键是否切换趴下 / 站起（所有者 2026-12-16：「狙击手现在可以使用技能键陆游（无限制，参考变形变尸体）」）：
     * 没有冷却、时长与消耗，只有所有职业技能共有的锁。眩晕或沉默只拒绝按键，狙击手保持原来的姿势。
     */
    public static boolean mayToggleProne(boolean sniper, boolean roundActive, boolean aliveParticipant,
                                         boolean swallowed, boolean stunned, boolean silenced,
                                         boolean roleSkillBlocked) {
        return sniper && roundActive && aliveParticipant && !swallowed && !stunned && !silenced && !roleSkillBlocked;
    }

    /**
     * Whether a press leaves a prone Sniper down: they are held in the crawl where not even a crouch fits (a
     * one-block gap). Vanilla keeps the crawl pose there whatever the flag says, so standing up would only switch the
     * prone-kill reveal off for a Sniper who goes on crawling.
     * 按键是否让趴着的狙击手继续趴着：其正被保持在匍匐姿势，且所在位置连潜行都容不下（一格高的缝隙）。无论标记如何，原版在那里都会
     * 保持匍匐姿势，此时“站起”只会让仍在匍匐的狙击手不再因趴着击杀而暴露。
     */
    public static boolean staysProne(boolean prone, boolean heldInCrawl, boolean roomToCrouch) {
        return prone && heldInCrawl && !roomToCrouch;
    }

    /**
     * Whether a prone Sniper is held in the crawl pose this tick. A spectator, a rider and a sleeper keep vanilla's
     * pose, as vanilla never puts any of them in the swimming pose either (the Sphinx Hao crawl's rule).
     * 趴下的狙击手本刻是否被保持在匍匐姿势。旁观者、骑乘者与睡眠者保留原版姿势，原版同样从不让他们进入游泳姿势（与狮身豪陆泳
     * 的规则相同）。
     */
    public static boolean forcesCrawl(boolean prone, boolean spectator, boolean riding, boolean sleeping) {
        return prone && !spectator && !riding && !sleeping;
    }

    /**
     * Whether a death gives away the Sniper who answers for it: a kill of someone else, made while lying prone, in a
     * running round, that Last Stand did not take back. Judged when the victim dies, with any weapon.
     * 一次死亡是否让为之负责的狙击手暴露：在进行中的对局里趴着击杀了别人，且该死亡没有被背水一战收回。在受害者死亡时判定，
     * 不论武器。
     */
    public static boolean revealsProneKill(boolean roundActive, boolean sniperAlive, boolean prone, boolean selfKill,
                                           boolean lastStandIntercepted) {
        return roundActive && sniperAlive && prone && !selfKill && !lastStandIntercepted;
    }
}
