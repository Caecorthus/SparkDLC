package dev.caecorthus.sparkdlc.timestop.api;

import dev.caecorthus.sparkdlc.timestop.TimeStopRules;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Contract of the time stop feature (adapted from StarRailExpress, owner 2026-12-08): one time stop at a time on the
 * server; while it runs, every living participant who is not a mover is frozen (no movement, no action) and the world's
 * non-player entities stand still. Movers are the owner plus whoever a registered {@link MoverRule} admits.
 * 时停功能的契约（改编自 StarRailExpress，所有者 2026-12-08）：服务器上同一时间只有一次时停；时停期间，除可行动者外的每名存活
 * 参与者都被冻结（不能移动、不能行动），世界里的非玩家实体也静止。可行动者是发起者，以及任一已注册 {@link MoverRule} 放行的人。
 */
public final class TimeStops {
    private TimeStops() {
    }

    /**
     * Decides whether a player other than the owner moves during a time stop. A feature registers its rule at start-up.
     * 决定发起者以外的玩家在时停中能否行动。功能在启动时注册自己的规则。
     */
    @FunctionalInterface
    public interface MoverRule {
        boolean movesDuring(ServerPlayerEntity player, ServerPlayerEntity owner);
    }

    /**
     * Starts a time stop of {@code ticks} owned by {@code owner}, announcing {@code title} to every player.
     * Returns false (and changes nothing) when a time stop already runs, no round is active (Wathe status ACTIVE in the
     * owner's world), the owner is not a living participant or {@code ticks} is not positive. Every player hears the
     * stop cue and sees {@code title} as a title; the mover rules are asked once, here.
     * 开始一次由 {@code owner} 发起、持续 {@code ticks} 刻的时停，并向所有玩家播报 {@code title}。
     * 已有时停在进行、没有进行中的回合（发起者所在世界的 Wathe 状态不是 ACTIVE）、发起者不是存活参与者或 {@code ticks} 不为正时
     * 返回 false，且不做任何改变。所有玩家都会听到时停提示音并看到 {@code title} 标题；可行动规则只在此时询问一次。
     */
    public static boolean start(ServerPlayerEntity owner, int ticks, Text title) {
        return TimeStopService.start(owner, ticks, title);
    }

    /**
     * Runs the role's cost once when the stop starts, before freezing players or sending announcements. A refused
     * request spends nothing. / 时停开始时，在冻结玩家和播报前结算一次职业消耗。请求被拒绝时不消耗。
     */
    public static boolean start(ServerPlayerEntity owner, int ticks, Text title, Runnable spend) {
        return TimeStopService.start(owner, ticks, title, spend);
    }

    /** Whether a time stop runs on this player's server. / 该玩家所在服务器是否正在时停。 */
    public static boolean isActive(ServerPlayerEntity anyPlayer) {
        return TimeStopService.isActive(anyPlayer);
    }

    /** Whether this player is frozen by the running time stop. / 该玩家是否被当前时停冻结。 */
    public static boolean isFrozen(ServerPlayerEntity player) {
        return TimeStopService.isFrozen(player);
    }

    /**
     * Takes a mover's freedom away for the rest of the running time stop (it freezes where it stands); does nothing
     * when no time stop runs or the player is already frozen.
     * 在当前时停剩余时间里收回某名可行动者的行动能力（原地冻结）；没有时停或该玩家已被冻结时不做任何事。
     */
    public static void revokeMovement(ServerPlayerEntity player) {
        TimeStopService.revokeMovement(player);
    }

    /**
     * Makes a player a mover for the rest of the running time stop, the inverse of {@link #revokeMovement}: for a
     * feature whose mover rule starts to hold for someone in the middle of a stop (the rules themselves are asked only
     * when a stop starts). Does nothing when no time stop runs or the player already moves; every client is told.
     * 让某名玩家在当前时停剩余时间里成为可行动者，与 {@link #revokeMovement} 相反：供可行动规则在时停中途才对某人成立的功能使用
     * （规则本身只在时停开始时询问）。没有时停或该玩家本就能行动时不做任何事；会通知所有客户端。
     */
    public static void grantMovement(ServerPlayerEntity player) {
        TimeStopService.grantMovement(player);
    }

    /**
     * Registers a mover rule; call at start-up only. Rules are asked when a stop starts, for each living participant
     * other than the owner; one yes is enough. A feature whose rule can start to hold mid-stop also calls
     * {@link #grantMovement} at that moment.
     * 注册可行动规则；只在启动时调用。时停开始时，对发起者以外的每名存活参与者询问各规则，任一规则同意即可行动。规则可能在时停中途
     * 才成立的功能，还要在那一刻调用 {@link #grantMovement}。
     */
    public static void registerMoverRule(MoverRule rule) {
        TimeStopService.registerMoverRule(rule);
    }

    /**
     * Registers a hold rule; call at start-up only. While a rule says yes for a player, the server refuses that
     * player's movement and actions through the time stop's own seams (move packets ignored without a teleport back,
     * drop and hand swap refused, no floating kick, the stun-column action payloads dropped, item, block and entity use
     * and attacks refused), but no time stop runs: the world, the round clock, voice and {@link #isFrozen} are
     * untouched, and nothing is shown. The rule's owner tells its own clients to stand still. The rule is asked on the
     * server thread for every such packet, so it must be a cheap read. (The Priest's time acceleration, 2026-12-09.)
     * 注册定身规则；只在启动时调用。规则对某玩家成立期间，服务端通过时停自己的接缝拒绝该玩家的移动与行动（忽略移动包且不传送
     * 回去、拒绝丢弃与换手、不因悬空踢出、丢弃眩晕列的动作数据包、拒绝使用物品、方块、实体与攻击），但并没有时停在进行：世界、
     * 对局时钟、语音与 {@link #isFrozen} 都不受影响，也不显示任何东西。规则的所属功能自行通知其客户端停住。每个此类数据包都会在
     * 服务端线程询问规则，因此它必须是廉价读取。（神父的时间加速，2026-12-09。）
     */
    public static void registerHoldRule(java.util.function.Predicate<ServerPlayerEntity> rule) {
        TimeStopService.registerHoldRule(rule);
    }

    /**
     * Whether a time stop or a hold rule can touch this player at all: a living round participant who is neither a
     * spectator nor in creative; the dead, spectators, creative admins and players outside the round never are. A pure
     * read of synced state, so both sides give the same answer: a hold rule and its client half ask it to decide whom
     * they hold (the Priest's time acceleration, 2026-12-09).
     * 时停或定身规则究竟能否影响该玩家：存活的对局参与者，且既非旁观也非创造模式；死者、旁观者、创造模式的管理员与对局之外的玩家
     * 永远不受影响。只读取已同步的状态，因此两端答案一致：定身规则及其客户端部分用它决定定住谁（神父的时间加速，2026-12-09）。
     */
    public static boolean canAffect(@Nullable PlayerEntity player) {
        return TimeStopRules.isAffected(player);
    }

    /**
     * Whether the server refuses this player's movement and actions right now: frozen by the running time stop or held
     * by a registered hold rule. / 服务端此刻是否拒绝该玩家的移动与行动：被进行中的时停冻结，或被已登记的定身规则定住。
     */
    public static boolean isHeld(ServerPlayerEntity player) {
        return TimeStopService.isHeld(player);
    }

    /**
     * A newly held player lets go of what it uses, wakes up and stops where it stands, as at the start of a stop.
     * 刚被定住的玩家松开正在使用的物品、醒来并停在原地，与时停开始时相同。
     */
    public static void holdStill(ServerPlayerEntity player) {
        TimeStopService.holdStill(player);
    }

    /**
     * Ticks left in the time stop running on this player's server, or 0 when none runs.
     * 该玩家所在服务器上进行中的时停还剩多少刻；没有时停时为 0。
     */
    public static int remainingTicks(ServerPlayerEntity anyPlayer) {
        return TimeStopService.remainingTicks(anyPlayer);
    }
}
