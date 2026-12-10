package dev.caecorthus.sparkdlc.round.clock;

import net.minecraft.world.World;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Rule list for "the round clock does not count down by itself right now". Wathe's {@code GameTimeComponent} ticks on
 * both sides (the client counts down between syncs), so a rule is asked on both: it must answer from state the asking
 * side really has (the server its own state, a client what the server last sent it) and must be a cheap read. While
 * any rule holds, the whole natural tick is skipped ({@code mixin.sabotage.GameTimeComponentHaltMixin}); writers of
 * the clock ({@code setTime}, {@code addTime}, a direct field write) are untouched. The core names no feature: the
 * owner registers at start-up (the Priest's time acceleration, 2026-12-09).
 * “对局时钟此刻不自行倒数”的规则列表。Wathe 的 {@code GameTimeComponent} 在两端都 tick（客户端在两次同步之间自行倒数），因此
 * 规则在两端都会被询问：它必须依据询问方真正拥有的状态作答（服务端读自身状态，客户端读服务端最近发来的状态），且必须是廉价读取。
 * 任一规则成立时，整个自然 tick 被跳过（{@code mixin.sabotage.GameTimeComponentHaltMixin}）；写时钟的代码（{@code setTime}、
 * {@code addTime}、直接写字段）不受影响。核心不点名任何功能：由所属功能在启动时注册（神父的时间加速，2026-12-09）。
 */
public final class RoundClockHolds {
    private static final List<Predicate<World>> HOLDS = new CopyOnWriteArrayList<>();

    private RoundClockHolds() {
    }

    /** Registers a hold rule; call at start-up only. / 注册停表规则；只在启动时调用。 */
    public static void register(Predicate<World> hold) {
        HOLDS.add(Objects.requireNonNull(hold, "hold"));
    }

    /** Whether a registered rule holds the natural countdown in {@code world}. / 是否有已注册规则让该世界的时钟停止自然倒数。 */
    public static boolean holdsNaturalTick(World world) {
        if (world == null) {
            return false;
        }
        for (Predicate<World> hold : HOLDS) {
            if (hold.test(world)) {
                return true;
            }
        }
        return false;
    }
}
