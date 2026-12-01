package dev.caecorthus.sparkdlc.client.item.blade;

/**
 * The pure decisions of the client half of the blade mechanic ({@code item.blade.BladeRules}). The server is the
 * authority on every one of them: a stab it does not accept is dropped without an answer, and only it ends a stance.
 * What the client decides is what to send for a click, what to show, and for how long to show a stance it has good
 * reason to expect before the server's first packet about it arrives. Nothing here knows a player, an item or a
 * round.
 *
 * <p>With health mode off {@link #raised} is false whatever else is true, and every caller stops there: the attack
 * key, the use key, the poses and the HUD are then what they were.</p>
 *
 * 刀刃机制客户端部分的纯判定（{@code item.blade.BladeRules}）。每一项都以服务端为准：它不接受的刺击会被无声丢弃，也只有它能结束
 * 架势。客户端决定的只是：一次点击该发送什么、该显示什么，以及在服务端关于架势的第一个数据包到达之前，把一个有充分理由预期的
 * 架势显示多久。本类不涉及玩家、物品或对局。
 *
 * <p>血量模式关闭时，无论其他条件如何，{@link #raised} 都为 false，所有调用方都止步于此：攻击键、使用键、姿势与 HUD 都与以往
 * 相同。</p>
 */
public final class BladeClientRules {
    /**
     * For how many client ticks a stance the client expects is shown before the server has said anything about it.
     * Half a second covers the round trip of a slow connection; an expectation the server does not confirm in that
     * time is dropped.
     * 在服务端尚未就架势作出任何表示之前，客户端把一个预期中的架势显示多少个客户端刻。半秒足以覆盖慢速连接的往返；在此期间未获
     * 服务端确认的预期会被放弃。
     */
    public static final int PREDICTION_TICKS = 10;

    private BladeClientRules() {
    }

    /**
     * Whether a player's blade is shown and treated as raised: health mode is on, and the server says the player is
     * in the stance or, for the local player only, the client expects that stance ({@code predicted}).
     * 某名玩家的刀是否按“举起”显示与处理：血量模式开启，并且服务端表明该玩家处于架势中，或者（仅限本地玩家）客户端预期该架势
     * （{@code predicted}）。
     */
    public static boolean raised(boolean healthMode, boolean stanceActive, boolean predicted) {
        return healthMode && (stanceActive || predicted);
    }

    /**
     * Whether a press of the attack key is a stab of the raised blade (in either hand, {@code BladeStance.bladeHand})
     * instead of a vanilla attack: the blade is raised, the holder is not a spectator, the blade is not cooling down and the traits do not block the holder's
     * weapon action (the server refuses all three). With no target in reach such a press is
     * a pure miss: vanilla's attack does not run for it either.
     * 按下攻击键是否是举起的刀（任一只手，{@code BladeStance.bladeHand}）的一次刺击而非原版攻击：刀已举起、持有者不是旁观者、刀不在冷却中，并且词条没有禁用持有者的武器
     * 动作（这三种情况服务端都会拒绝）。距离内没有目标时，这样的按下是一次纯粹的挥空，原版攻击同样不会执行。
     */
    public static boolean stabsOnClick(boolean raised, boolean spectator, boolean coolingDown, boolean actionBlocked) {
        return raised && !spectator && !coolingDown && !actionBlocked;
    }

    /** Where a press of the attack key goes when the raised blade is in the off hand. / 举起的刀在副手时，一次攻击键按下的去向。 */
    public enum OffHandPress {
        /** The off-hand blade stabs at the read of the press. / 副手的刀在读取按下时即刺出。 */
        STAB_NOW,
        /**
         * Vanilla's {@code doAttack} for the press decides: it stabs only if no main-hand item claimed the press first.
         * 由原版为这次按下执行的 {@code doAttack} 决定：只有没有主手物品先占用这次按下时才刺出。
         */
        STAB_UNLESS_CLAIMED,
        /** The press is the main hand's alone. / 这次按下只归主手。 */
        MAIN_HAND
    }

    /**
     * Where a press goes that an off-hand raised blade would stab with (owner 2026-12-01, the main hand wins). A
     * main-hand item that handles the attack key itself claims the press by cancelling {@code doAttack} at HEAD (the
     * Potion launcher, AXMC, M16A4, M32A1, Wither Gohei, the Accountant's passbook, the Timekeeper's watch, the Death
     * Ray...), so outside an item use the stab waits for {@code doAttack}'s body, which runs only when none did
     * ({@link OffHandPress#STAB_UNLESS_CLAIMED}). During an item use vanilla calls no {@code doAttack}, so there is
     * nothing to ask: the press is the main hand's when the main hand is the one in use or holds anything at all, and
     * the off-hand blade, held up by the use key, stabs at once only over an empty main hand.
     * 副手举起的刀本会用来刺出的一次按下的去向（所有者 2026-12-01，主手优先）。自行处理攻击键的主手物品会在 HEAD 处取消
     * {@code doAttack} 来占用这次按下（药水炮筒、AXMC、M16A4、M32A1、凋灵御币、会计的存折、守时人的怀表、死光……），因此在
     * 物品使用之外，刺击要等到 {@code doAttack} 的方法体——只有在没有任何物品占用时它才会执行
     * （{@link OffHandPress#STAB_UNLESS_CLAIMED}）。物品使用期间原版不调用 {@code doAttack}，无从询问：主手正在使用，或主手
     * 持有任何东西时，这次按下归主手；被使用键举着的副手刀只有在主手为空时才立即刺出。
     */
    public static OffHandPress offHandPress(boolean usingItem, boolean mainHandInUse, boolean mainHandEmpty) {
        if (!usingItem) {
            return OffHandPress.STAB_UNLESS_CLAIMED;
        }
        return !mainHandInUse && mainHandEmpty ? OffHandPress.STAB_NOW : OffHandPress.MAIN_HAND;
    }

    /**
     * Whether the client expects a stance from a release of the use key, mirroring what the server decides when that
     * release arrives ({@code BladeRules.raises} under {@code BladeStance.maySharpen}): the holder may raise a stance,
     * is not in one, the item use did not already meet one, the client's own count of the charge is full, and the
     * holder is not one who stabs without any stance.
     * 客户端是否因松开使用键而预期出现架势——镜像服务端在该松手到达时的判定（{@code BladeStance.maySharpen} 之下的
     * {@code BladeRules.raises}）：持有者可以举起架势、当前不在架势中、这次物品使用此前没有遇到过架势、客户端自己的蓄力计数已满，
     * 并且持有者不属于完全不需要架势即可刺出的那一类。
     */
    public static boolean expectsStanceAtRelease(boolean maySharpen, boolean inStance, boolean useMetStance,
                                                 boolean sharpened, boolean alwaysReady) {
        return maySharpen && !inStance && !useMetStance && sharpened && !alwaysReady;
    }

    /**
     * Whether the use key is refused because of a stance the client only expects so far: the same answer
     * {@code BladeStance.blocksUse} gives once the stance is known (a blade in either hand, unless its holder is
     * always ready with it or raises it in the stance as a guard), so that no charge is predicted in between.
     * 使用键是否因一个目前仅为客户端预期的架势而被拒绝：与架势确知之后 {@code BladeStance.blocksUse} 的回答相同（任一只手中的刀，
     * 除非其持有者随时可用它刺出，或在架势中把它举起作为格挡），从而在两者之间不会预测出一次蓄力。
     */
    public static boolean refusesUse(boolean predicted, boolean holdsBlade, boolean alwaysReady,
                                     boolean raisesInStance) {
        return predicted && holdsBlade && !alwaysReady && !raisesInStance;
    }

    /**
     * How much of the stance is left, 0 to 1, for the gauge: full for a stance the client only expects, otherwise
     * the ticks left over the stance's length, moving down inside a tick but never to nothing while the server has
     * not ended the stance.
     * 架势还剩多少（0 到 1），供仪表使用：仅为客户端预期的架势读满；否则为剩余刻数除以架势总时长，并在一刻之内连续下降，但只要
     * 服务端尚未结束架势就不会降到零。
     */
    public static float stanceFill(int ticksLeft, float partialTick, int stanceTicks, boolean predictedOnly) {
        if (predictedOnly || stanceTicks <= 0) {
            return 1.0F;
        }
        float partial = Math.max(0.0F, Math.min(1.0F, partialTick));
        // The client's own countdown stops at 1 until the server ends the stance, so the last tick does not drain.
        // 在服务端结束架势之前，客户端自己的倒计时停在 1，因此最后一刻不再继续下降。
        float left = ticksLeft <= 1 ? Math.max(0, ticksLeft) : ticksLeft - partial;
        return Math.max(0.0F, Math.min(1.0F, left / stanceTicks));
    }
}
