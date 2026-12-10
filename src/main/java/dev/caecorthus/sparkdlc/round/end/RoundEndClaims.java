package dev.caecorthus.sparkdlc.round.end;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.world.ServerWorld;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Rule lists for a feature whose own sequence decides how a round ends (the Priest's chant, 2026-12-09). The core and
 * the trait feature ask them; they name no role. Two questions, each answered by "any registered rule says yes":
 * <ul>
 * <li>{@link #isOwned}: a sequence owns the end of this round. From then on nothing else starts or ends it: no Final
 * Moment is triggered or timed out, and neither a pending Last Stand nor a Final Moment Loose End vetoes the end the
 * owner decides. The owner blocks every other result itself, in its own {@code CheckWinCondition} phase.</li>
 * <li>{@link #vetoes}: asked at the one place Wathe is about to announce a winner (after every
 * {@code CheckWinCondition} listener), with the final result; true keeps the round running for this tick.</li>
 * </ul>
 * Server thread only; rules are registered at start-up, are cheap reads, and stay for the process lifetime.
 * 供“由自身流程决定对局如何结束”的功能使用的规则列表（神父的咏诵，2026-12-09）。核心与词条功能查询它们；它们不点名任何职业。
 * 两个问题，都是“任一已注册规则同意即成立”：
 * <ul>
 * <li>{@link #isOwned}：某个流程接管了本局的结束。此后别的机制既不能开始也不能结束对局：不会触发终局时刻、终局时刻也不会
 * 超时结算，背水一战的待复活与终局亡命徒都不否决接管者决定的结束。接管者在自己的 {@code CheckWinCondition} 阶段里自行拦下
 * 其他所有结果。</li>
 * <li>{@link #vetoes}：在 Wathe 即将宣布胜者的唯一位置（所有 {@code CheckWinCondition} 监听器之后）以最终结果询问；
 * 返回 true 则本 tick 对局继续。</li>
 * </ul>
 * 仅服务端线程；规则在启动时注册，都是廉价读取，在进程生命周期内有效。
 */
public final class RoundEndClaims {
    /** Asked with the result Wathe is about to announce. / 以 Wathe 即将宣布的结果询问。 */
    @FunctionalInterface
    public interface Veto {
        boolean vetoes(ServerWorld world, GameWorldComponent game, GameFunctions.WinStatus status);
    }

    private static final List<Predicate<ServerWorld>> OWNERS = new CopyOnWriteArrayList<>();
    private static final List<Veto> VETOES = new CopyOnWriteArrayList<>();

    private RoundEndClaims() {
    }

    /** Registers an owner rule; call at start-up only. / 注册接管规则；只在启动时调用。 */
    public static void registerOwner(Predicate<ServerWorld> owner) {
        OWNERS.add(Objects.requireNonNull(owner, "owner"));
    }

    /** Registers a veto rule; call at start-up only. / 注册否决规则；只在启动时调用。 */
    public static void registerVeto(Veto veto) {
        VETOES.add(Objects.requireNonNull(veto, "veto"));
    }

    /** Whether a registered sequence owns the end of the round in {@code world}. / 是否有已注册流程接管了该世界对局的结束。 */
    public static boolean isOwned(ServerWorld world) {
        if (world == null) {
            return false;
        }
        for (Predicate<ServerWorld> owner : OWNERS) {
            if (owner.test(world)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a registered rule keeps the round running although Wathe is about to announce {@code status}. Every rule
     * is asked, so each one sees the result even when an earlier rule already vetoed it.
     * 尽管 Wathe 即将宣布 {@code status}，是否有已注册规则要求对局继续。每条规则都会被询问，因此即使前面的规则已否决，后面的规则
     * 也能看到这一结果。
     */
    public static boolean vetoes(ServerWorld world, GameWorldComponent game, GameFunctions.WinStatus status) {
        if (world == null || game == null || status == null) {
            return false;
        }
        boolean vetoed = false;
        for (Veto veto : VETOES) {
            vetoed |= veto.vetoes(world, game, status);
        }
        return vetoed;
    }
}
