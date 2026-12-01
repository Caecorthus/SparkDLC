package dev.caecorthus.sparkdlc.health;

import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * "The shields have already answered this hit." A lethal hit asks the shields before it lands and then, with the
 * pool lethal, runs an ordinary Wathe kill, on which the same shields have their kill hooks. Without this scope a
 * shield would be asked twice for one blow: harmless for most, but a hit that pierces would spend one more layer on
 * a victim who is dying anyway. {@link BodyDamageService#land} opens the scope around the kill of a lethal hit, for
 * exactly as long as that kill runs (for a kill made later by other code, {@link BodyDamageService#KILL_LATER},
 * until that code is done), and only if the shield stage was really asked about the hit
 * ({@link BodyHit#offeredToShields()}): the kill of environment damage, or of a hit that ignores shields, runs
 * outside it and meets every kill hook as it always did.
 *
 * <p>The query is for the kill hooks of the protections registered with {@link BodyDamageService#registerShield}:
 * inside {@link #shieldsAnswered} for their victim they answer "not mine" and spend nothing. Immunities and
 * death-savers (whatever acts on a real death: a counter-kill, a fake death, a revive) do not read it. The health
 * feature only keeps the scope; it touches no kill hook.</p>
 *
 * <p>Kept per thread as a stack, so a kill that lands another hit inside it nests correctly; a kill of another
 * player inside the scope is not covered by it.</p>
 *
 * “护盾已经就这一击作过答。”致死的受击在落下之前询问护盾，随后在血量池致死的情况下执行一次普通的 Wathe 击杀，而这些护盾在该
 * 击杀上同样挂有钩子。没有这个作用域，同一击会询问护盾两次：对多数护盾无害，但带穿透的受击会让一名本就将死的受害者再多消耗
 * 一层。{@link BodyDamageService#land} 在致死受击的击杀外围打开该作用域，时长恰为该击杀的执行期间（由其他代码稍后发起的击杀
 * {@link BodyDamageService#KILL_LATER}，则持续到那段代码结束），并且仅当护盾阶段确实就这一击被询问过时才打开
 * （{@link BodyHit#offeredToShields()}）：环境伤害或无视护盾的受击，其击杀在作用域之外执行，各击杀钩子照旧作答。
 *
 * <p>该查询供通过 {@link BodyDamageService#registerShield} 注册的保护的击杀钩子使用：对其受害者而言处于
 * {@link #shieldsAnswered} 之内时，它们回答“与我无关”且不消耗任何东西。免疫与救死机制（凡是作用于真实死亡的：反杀、假死、
 * 复活）不读取它。血量功能只负责维护这个作用域，不触碰任何击杀钩子。</p>
 *
 * <p>按线程以栈保存，因此击杀过程中再落下另一次受击时能正确嵌套；作用域内对另一名玩家的击杀不在其覆盖范围内。</p>
 */
public final class BodyHitScope {
    private static final ThreadLocal<List<BodyHit>> ANSWERED = ThreadLocal.withInitial(ArrayList::new);

    private BodyHitScope() {
    }

    /**
     * Whether a kill of {@code victim} that runs right now is the kill of a hit the shields have already answered:
     * a shield's kill hook then answers "not mine". False outside any such kill, for any other player, and for the
     * kill of a hit the shields were never asked about.
     * 此刻正在执行的对 {@code victim} 的击杀，是否属于护盾已经作过答的那次受击：若是，护盾的击杀钩子应回答“与我无关”。不在任何
     * 此类击杀之中、对其他玩家、以及对从未询问过护盾的受击的击杀，均为 false。
     */
    public static boolean shieldsAnswered(ServerPlayerEntity victim) {
        return answeredHit(victim) != null;
    }

    /**
     * The hit whose kill of {@code victim} is running and which the shields have already answered (the innermost
     * one), or null: for a hook that also wants its death reason, its killer or its origin.
     * 其对 {@code victim} 的击杀正在执行、且护盾已经作过答的那次受击（取最内层），没有则为 null：供还需要其死因、凶手或来源位置
     * 的钩子使用。
     */
    public static @Nullable BodyHit answeredHit(ServerPlayerEntity victim) {
        List<BodyHit> answered = ANSWERED.get();
        for (int index = answered.size() - 1; index >= 0; index--) {
            if (answered.get(index).victim() == victim) {
                return answered.get(index);
            }
        }
        return null;
    }

    /** Runs {@code kill} as the kill of {@code hit}, which the shields have answered. / 把 {@code kill} 作为护盾已作答的 {@code hit} 的击杀来执行。 */
    static void run(BodyHit hit, Runnable kill) {
        open(hit);
        try {
            kill.run();
        } finally {
            close(hit);
        }
    }

    static void open(BodyHit hit) {
        ANSWERED.get().add(hit);
    }

    static void close(BodyHit hit) {
        List<BodyHit> answered = ANSWERED.get();
        for (int index = answered.size() - 1; index >= 0; index--) {
            if (answered.get(index) == hit) {
                answered.remove(index);
                return;
            }
        }
    }
}
