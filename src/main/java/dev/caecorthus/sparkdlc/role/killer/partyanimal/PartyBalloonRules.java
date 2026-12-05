package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import java.util.List;

/**
 * Pure rules for the Party Balloon (派对气球), owner rules 2026-10-21:
 * 派对气球的纯规则，主人 2026-10-21 定下的规则：
 * <ul>
 *   <li>25 coins in the Party Animal's shop, right after Wathe's firecracker; stacks to 16; hidden while held.
 *   / 派对狂商店 25 金币，紧跟在 Wathe 鞭炮之后；最多叠 16 个；手持时别人看不见。</li>
 *   <li>Right-click a player within 3 blocks (eye to hitbox) in sight: the balloon is consumed and the target is
 *   marked for the rest of the round, without being told. / 右键 3 格内（眼睛到碰撞箱）且在视线中的玩家：消耗一个气球，
 *   目标本局被标记，本人不会得知。</li>
 *   <li>Any faction, killer teammates and Undercovers at any stage included (owner 2026-10-25), and a balloon makes
 *   anyone Partygoer prey ({@link PartyAnimalRules#isValidPrey}). / 任何阵营都能给，包括杀手队友与任何阶段的卧底
 *   （主人 2026-10-25）；被塞气球的人一律是派对客的猎物（见 PartyAnimalRules#isValidPrey）。</li>
 *   <li>A refusal keeps the balloon. / 被拒绝时不消耗气球。</li>
 *   <li>The Party Animal sees marked players in an always-on yellow outline. / 派对狂常驻看到被标记玩家的黄色描边。</li>
 *   <li>Owner 2026-11-30: use never reads the role. Whoever holds a balloon can give it, and sees the yellow outline
 *   on the players that holder marked; the shop entry and the view of every balloon stay with the Party Animal.
 *   / 所有者 2026-11-30：使用不再读取身份。谁持有气球谁就能塞，并能看到自己塞过气球的玩家的黄色描边；商店条目与
 *   “看到所有气球”仍归派对狂。</li>
 * </ul>
 */
public final class PartyBalloonRules {
    public static final String ENTRY_ID = "sparkdlc_party_balloon";
    /** Wathe's killer-shop firecracker; the balloon goes right after it. / Wathe 杀手商店的鞭炮；气球紧随其后。 */
    public static final String AFTER_ENTRY_ID = "firecracker";
    public static final int PRICE = 25;
    public static final int MAX_STACK = 16;
    /** Same reach as NoellesRoles' helium mark ({@code squaredDistanceTo <= 9.0}). / 与 NoellesRoles 氦气标记距离一致。 */
    public static final double RANGE = 3.0D;

    public static final int HIGHLIGHT_COLOR = 0xFFD84A;
    /**
     * Above NoellesRoles' helium pink (its Party Animal branch answers {@code always(color)}, priority 0), so the
     * yellow wins on a player who is both. Below the Black Raven teammate colour (+50), every explicit
     * {@code skip()} (+100, e.g. NoellesRoles' Jester Moment) and the Professor's invisibility skip (300).
     * 高于 NoellesRoles 氦气粉色（其派对狂分支返回 {@code always(color)}，优先级 0），同时受两者影响的玩家显示黄色。
     * 低于黑羽鸦队友色（+50）、所有显式 {@code skip()}（+100，如 NoellesRoles 小丑时刻）与教授隐身跳过（300）。
     */
    public static final int HIGHLIGHT_PRIORITY = 45;

    public enum Verdict {
        OK,
        UNAVAILABLE,
        ALREADY_MARKED,
        OUT_OF_RANGE
    }

    private PartyBalloonRules() {
    }

    /**
     * Giving a balloon. The user must be a living participant of an active round, not swallowed, whatever the role
     * (owner 2026-11-30: use never reads the role); the target a living participant, not swallowed, allowed by the
     * faction core. Then: already marked, reach and sight. The target's faction never matters.
     * 塞气球。使用者须为进行中对局里存活且未被吞下的参与者，不论身份（所有者 2026-11-30：使用不再读取身份）；目标须为
     * 存活参与者、未被吞下且阵营核心允许。之后依次检查：已被标记、距离与视线。目标阵营不影响结果。
     */
    public static Verdict verdict(boolean userIsLivingParticipant, boolean userSwallowed,
                                  boolean targetIsLivingParticipant, boolean targetSwallowed, boolean factionAllows,
                                  boolean targetMarked, double eyeToHitboxSquared, boolean lineOfSight) {
        if (!userIsLivingParticipant || userSwallowed || !targetIsLivingParticipant || targetSwallowed
                || !factionAllows) {
            return Verdict.UNAVAILABLE;
        }
        if (targetMarked) {
            return Verdict.ALREADY_MARKED;
        }
        if (eyeToHitboxSquared > RANGE * RANGE || !lineOfSight) {
            return Verdict.OUT_OF_RANGE;
        }
        return Verdict.OK;
    }

    /**
     * Shop slot: right after the first firecracker, or at the end when another provider removed it.
     * 商店位置：紧跟第一个鞭炮之后；若鞭炮已被其他提供方移除则放在末尾。
     */
    public static int shopInsertIndex(List<String> entryIds) {
        int firecracker = entryIds.indexOf(AFTER_ENTRY_ID);
        return firecracker >= 0 ? firecracker + 1 : entryIds.size();
    }

    /**
     * The yellow outline on a viewer's client: a living viewer, a living target whose mark this client was sent, and
     * not a Survival Master hidden behind an obstacle (NoellesRoles' {@code hiddenSurvivalMaster}, also honoured by
     * its helium pink). The viewer's role is not an input: the server sends the mark only to the viewers who may see
     * it ({@link #markShownTo}).
     * 观察者客户端上的黄色描边：存活的观察者、存活且其标记已发给本客户端的目标，且目标不是被障碍物遮挡的生存大师
     * （NoellesRoles 的 {@code hiddenSurvivalMaster}，其氦气粉色同样遵守）。观察者的身份不是输入：服务端只把标记发给
     * 可以看到它的观察者（见 {@link #markShownTo}）。
     */
    public static boolean showsHighlight(boolean viewerIsLiving, boolean targetAlive, boolean targetMarked,
                                         boolean hiddenSurvivalMaster) {
        return viewerIsLiving && targetAlive && targetMarked && !hiddenSurvivalMaster;
    }

    /**
     * Who is sent a player's mark: every Party Animal (the role's view of all balloons, unchanged) and whoever gave
     * that balloon, whatever that player's role (owner 2026-11-30).
     * 一名玩家的标记发给谁：所有派对狂（该身份可见全部气球，不变），以及塞出这个气球的人，不论其身份（所有者 2026-11-30）。
     */
    public static boolean markShownTo(boolean viewerIsPartyAnimal, boolean viewerGaveTheBalloon) {
        return viewerIsPartyAnimal || viewerGaveTheBalloon;
    }
}
