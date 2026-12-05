package dev.caecorthus.sparkdlc.sabotage;

/**
 * Who the server grants blackout line vision: the short-range outline of blocks a client draws for a player whom the
 * blackout itself has blinded. Pure, free of Minecraft types so local tests compile it alone.
 * 服务端把熄灯线条视野给谁：客户端为被熄灯本身致盲的玩家绘制的近距离方块轮廓。纯规则，不依赖 Minecraft 类型，
 * 便于本地测试单独编译。
 *
 * <p>Owner 2026-12-02: only Blindness that comes from Wathe's blackout earns the lines. Whoever is also blinded by
 * anything else (hypnosis, the Specter's scare, a Holy Flash, any other deliberate blindness) stays fully blind while
 * that lasts; whoever has Night Vision (killers, Veteran, Savior, gin ...) sees anyway and gets nothing; whoever had
 * the blackout Blindness cancelled (the Blind, crow form, gin immunity ...) was never blinded by it and gets nothing.
 * 所有者 2026-12-02：只有来自 Wathe 熄灯的失明才会得到线条。同时被其他来源致盲（催眠、幽灵的惊吓、圣光弹以及任何其他
 * 刻意致盲）的玩家在该来源持续期间保持完全失明；拥有夜视的玩家（杀手、老兵、救世主、金酒……）本来就看得见，不给；
 * 熄灯失明被取消的玩家（盲人、乌鸦形态、金酒免疫……）从未被熄灯致盲，也不给。</p>
 *
 * <p>Since 2026-12-05 (the owner found the lines never showed in a round) the lights sabotage counts too. Its outage
 * darkens the map without any Blindness, and it is the only blackout a round can start (Wathe's shop entry is gone),
 * so the players Wathe's effect pass would have blinded are granted the lines by {@link #grantedInOutage}: the same
 * people as above, except that any Blindness on them now comes from something else and keeps them fully blind.
 * 自 2026-12-05 起（所有者发现对局里从未出现线条）灯光破坏同样算。它的熄灯不施加任何失明就让全图变黑，而且是对局中唯一能
 * 发起的熄灯（Wathe 的商店条目已移除），所以 Wathe 的效果循环本会致盲的玩家由 {@link #grantedInOutage} 给予线条：人群与
 * 上面相同，只是此时他们身上的任何失明都来自别处，并让其保持完全失明。</p>
 */
public final class BlackoutLineSightRules {
    /**
     * Wathe re-applies the blackout Blindness every tick of a blackout, so a mark older than this means Wathe stopped
     * blinding the player (a listener began cancelling, the player died or the blackout ended). One tick of slack
     * keeps the answer independent of whether the check runs before or after Wathe's tick.
     * Wathe 在熄灯的每一刻都会重新施加熄灯失明，因此早于此值的标记说明 Wathe 已不再致盲该玩家（某个监听器开始取消、
     * 玩家死亡或熄灯结束）。多留一刻余量，使结果与检查发生在 Wathe tick 之前还是之后无关。
     */
    public static final long BLACKOUT_MARK_SLACK_TICKS = 1L;
    /** Recorded for a Blindness that never runs out on its own. / 不会自行结束的失明所记录的结束刻。 */
    public static final long FOREVER = Long.MAX_VALUE;

    private BlackoutLineSightRules() {
    }

    /**
     * Whether the player is granted line vision right now.
     * 此刻是否给予该玩家线条视野。
     *
     * @param blackoutActive  a Wathe blackout is on in the player's world / 玩家所在世界正在熄灯
     * @param playingAndAlive Wathe's playing-and-alive, and not a spectator / Wathe 意义上的存活参与者且不是旁观者
     * @param blackoutBlinded Wathe applied its blackout Blindness to the player this tick or the last
     *                        / Wathe 在本刻或上一刻向该玩家施加了熄灯失明
     * @param blind           the player has Blindness now / 玩家此刻处于失明状态
     * @param nightVision     the player has Night Vision now / 玩家此刻拥有夜视
     * @param otherBlindness  another source blinds the player now (ledger or a registered veto)
     *                        / 此刻有其他来源致盲该玩家（记录表或已注册的否决）
     */
    public static boolean granted(boolean blackoutActive, boolean playingAndAlive, boolean blackoutBlinded,
                                  boolean blind, boolean nightVision, boolean otherBlindness) {
        return blackoutActive && playingAndAlive && blackoutBlinded && blind && !nightVision && !otherBlindness;
    }

    /**
     * Whether the player is granted line vision right now in a lights sabotage outage, which blinds nobody.
     * 灯光破坏的熄灯（不致盲任何人）中，此刻是否给予该玩家线条视野。
     *
     * @param blackoutActive  a Wathe blackout is on in the player's world / 玩家所在世界正在熄灯
     * @param playingAndAlive Wathe's playing-and-alive, and not a spectator / Wathe 意义上的存活参与者且不是旁观者
     * @param outageDarkened  Wathe would have applied its blackout Blindness to the player this tick or the last, and
     *                        the outage skipped it / Wathe 在本刻或上一刻本会向该玩家施加熄灯失明，而破坏熄灯跳过了它
     * @param blind           the player has Blindness now, which no outage gave / 玩家此刻处于失明状态（不是破坏熄灯给的）
     * @param nightVision     the player has Night Vision now / 玩家此刻拥有夜视
     * @param otherBlindness  another source blinds the player now (ledger or a registered veto)
     *                        / 此刻有其他来源致盲该玩家（记录表或已注册的否决）
     */
    public static boolean grantedInOutage(boolean blackoutActive, boolean playingAndAlive, boolean outageDarkened,
                                          boolean blind, boolean nightVision, boolean otherBlindness) {
        return blackoutActive && playingAndAlive && outageDarkened && !blind && !nightVision && !otherBlindness;
    }

    /**
     * Whether a mark set at {@code markTick} (a blackout Blindness, or an outage's skipped one) is still current.
     * 在 markTick 设下的标记（熄灯失明，或破坏熄灯跳过的那一次）是否仍然有效。
     */
    public static boolean blackoutMarkFresh(long markTick, long nowTick) {
        return markTick <= nowTick && nowTick - markTick <= BLACKOUT_MARK_SLACK_TICKS;
    }

    /**
     * The server tick an other-source Blindness of {@code durationTicks} applied at {@code nowTick} runs out; vanilla's
     * infinite duration ({@code -1}) never does.
     * 在 nowTick 施加、时长为 durationTicks 的其他来源失明在哪一服务端刻结束；原版的无限时长（-1）永不结束。
     */
    public static long otherBlindnessUntil(long nowTick, int durationTicks) {
        if (durationTicks < 0) {
            return FOREVER;
        }
        return nowTick + durationTicks;
    }

    /** Whether an other-source Blindness that runs out at {@code untilTick} still lasts. / 其他来源失明是否仍在持续。 */
    public static boolean otherBlindnessLasts(long untilTick, long nowTick) {
        return nowTick < untilTick;
    }

    /** Keeps the later of two end ticks when another source blinds again. / 其他来源再次致盲时保留较晚的结束刻。 */
    public static long extend(long currentUntil, long newUntil) {
        return Math.max(currentUntil, newUntil);
    }
}
