package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.timestop.TimeStopRules;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Side-agnostic view of the Priest's sequence for code that runs on both sides (Wathe's common-ticking round clock,
 * {@link PriestComponent}'s ramp, the client half's movement lock). The server reads its own session; a client reads
 * the last {@link PriestHeavenStateS2CPacket} it mirrored here, so common code never touches client classes (the
 * engine sabotage's {@code EngineHalt} pattern). The client half MUST call {@link #acceptClientState} for every state
 * packet and {@link #clearClientState} when it leaves the server.
 * 神父流程的两端通用视图，供两端都会执行的代码使用（Wathe 两端都 tick 的对局时钟、{@link PriestComponent} 的加速累计、客户端的
 * 移动锁）。服务端读取自己的会话；客户端读取它镜像到这里的最近一个 {@link PriestHeavenStateS2CPacket}，因此通用代码不会碰到
 * 客户端类（与动力破坏的 {@code EngineHalt} 相同的做法）。客户端部分必须为每个状态包调用 {@link #acceptClientState}，并在离开
 * 服务器时调用 {@link #clearClientState}。
 */
public final class PriestHeavenView {
    private static volatile PriestHeavenStateS2CPacket clientState = PriestHeavenStateS2CPacket.IDLE;

    private PriestHeavenView() {
    }

    /** Client: mirror a received state packet. / 客户端：镜像收到的状态包。 */
    public static void acceptClientState(@Nullable PriestHeavenStateS2CPacket state) {
        clientState = state == null ? PriestHeavenStateS2CPacket.IDLE : state;
    }

    /** Client: back to "no sequence" (disconnect). / 客户端：回到“没有流程”（断开连接）。 */
    public static void clearClientState() {
        clientState = PriestHeavenStateS2CPacket.IDLE;
    }

    /** Client: the last mirrored state; never null. / 客户端：最近镜像的状态；不为 null。 */
    public static PriestHeavenStateS2CPacket clientState() {
        return clientState;
    }

    /** The sequence's phase in {@code world}, as this side knows it. / 本端所知的该世界流程阶段。 */
    public static PriestHeavenPhase phase(@Nullable World world) {
        if (world == null) {
            return PriestHeavenPhase.IDLE;
        }
        return world.isClient() ? clientState.heavenPhase() : PriestHeavenService.phase(world);
    }

    /** ACCELERATING or FINALE in {@code world}. / 该世界处于加速或终章阶段。 */
    public static boolean isCinematic(@Nullable World world) {
        return phase(world).cinematic();
    }

    /**
     * Whether Wathe's round clock skips its natural tick in {@code world}: during ACCELERATING and FINALE the server
     * writes the clock itself. Registered into the core's {@code RoundClockHolds}.
     * Wathe 的对局时钟在该世界是否跳过自然 tick：加速与终章阶段由服务端自己写时钟。注册到核心的 {@code RoundClockHolds}。
     */
    public static boolean holdsRoundClock(@Nullable World world) {
        return isCinematic(world);
    }

    /**
     * Whether {@code player} is held still by the sequence: ACCELERATING or FINALE, and a living participant who is
     * neither a spectator nor in creative (the time stop's own "affected" rule). The server refuses such a player's
     * movement and actions; its client must stand still by itself.
     * 该玩家是否被流程定住：处于加速或终章阶段，且是既非旁观也非创造模式的存活参与者（时停自己的“受影响”规则）。服务端拒绝此类
     * 玩家的移动与行动；其客户端必须自行停住。
     */
    public static boolean holdsStill(@Nullable PlayerEntity player) {
        return player != null && isCinematic(player.getWorld()) && TimeStopRules.isAffected(player);
    }
}
