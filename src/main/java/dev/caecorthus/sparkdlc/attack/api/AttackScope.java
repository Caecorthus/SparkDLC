package dev.caecorthus.sparkdlc.attack.api;

import dev.caecorthus.sparkdlc.attack.AttackFrames;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * "This stage has already answered this attack." The attacks open on this thread, kept by the core: a classic attack
 * for exactly as long as its {@code killPlayer} call runs, and, around the kill of an attack whose stages a landing has
 * answered as a whole, a landing frame. A lethal pool hit asks its protections once, before it lands, and then runs
 * an ordinary Wathe kill on which the same protections have their kill hooks, so the pool opens a landing frame around
 * that kill: the immunity stage always answered, the shield stage answered when it was asked. A condition's damage (a
 * bleed tick, a broken limb's strain) asks no rule when it lands, and its kill is the condition's hit declared as an
 * attack that is not offered to shields ({@link #runWithoutShields}; owner ruling 1, 2026-12-03: shields cannot save a
 * player from bleeding out): no shield answers it, the immunities and the death-savers do.
 *
 * <p>The queries are for kill hooks. A protection's hook ({@link ClassicProtection}) stands down by itself; a native
 * layer this mod does not own (Wathe's psycho armour, NoellesRoles' layers) asks {@link #answered} for the shield stage
 * through its compat and answers "not mine" while it is true. Death-savers
 * (whatever acts on a real death: a counter-kill, a fake death, a revive) do not read it. Kept per thread as a stack, so
 * a kill that starts another attack inside it nests correctly; an attack of another player is not covered by it.</p>
 *
 * “该阶段已就这次攻击作过答。”本线程上打开的攻击，由核心维护：原模式攻击恰在其 {@code killPlayer} 调用执行期间打开；在落点已
 * 整体作答过各阶段的攻击的击杀外围，打开一个落点帧。致死的血量池受击在落下之前问过一次各项保护，随后执行一次普通的 Wathe 击杀，
 * 而同样的保护在该击杀上挂有钩子，因此血量池在该击杀外围打开落点帧：免疫阶段总是已作答，护盾阶段在被询问过时已作答。伤病状态的
 * 伤害（出血跳伤、骨折肢体的劳损）落下时不询问任何规则，其击杀是被声明为不交给护盾的攻击的伤病受击（{@link #runWithoutShields}；
 * 所有者裁决 1，2026-12-03：护盾不能救流血至死的玩家）：任何护盾都不对它作答，免疫与救死机制照常作答。
 *
 * <p>这些查询供击杀钩子使用。保护的钩子（{@link ClassicProtection}）会自行让位；本模组并不拥有的原生护盾层（Wathe 的疯魔护甲、
 * NoellesRoles 的护盾层）经其兼容层就护盾阶段询问 {@link #answered}，为真时回答“与我无关”。救死机制（凡作用于真实死亡的：反杀、假死、复活）不读取它。按线程以栈保存，因此击杀中
 * 发起的另一次攻击能正确嵌套；其他玩家的攻击不在其覆盖范围内。</p>
 */
public final class AttackScope {
    private AttackScope() {
    }

    /** The two stages of the protections. / 各项保护的两个阶段。 */
    public enum Stage {
        /** Asked about every attack. / 就每次攻击询问。 */
        IMMUNITIES,
        /** Asked about an attack offered to shields. / 就交给护盾的攻击询问。 */
        SHIELDS
    }

    /**
     * Whether a kill of {@code victim} that runs right now is the kill of an attack whose {@code stage} has answered
     * already as a whole: a hook of that stage then answers "not mine". False outside any such kill, for any other
     * player, inside a classic kill call (its hooks answer one by one), and for the shield stage of a pool hit the
     * shields were never asked about (environment damage, a hit that ignores shields).
     * 此刻正在执行的对 {@code victim} 的击杀，是否属于其 {@code stage} 已整体作过答的那次攻击：若是，该阶段的钩子应回答“与我无关”。
     * 不在此类击杀之中、对其他玩家、在原模式击杀调用之内（那里的钩子逐个作答），以及对从未询问过护盾的血量池受击（环境伤害、无视
     * 护盾的受击）的护盾阶段，均为 false。
     */
    public static boolean answered(ServerPlayerEntity victim, Stage stage) {
        AttackFrames.Frame frame = AttackFrames.innermost(victim);
        return frame != null && frame.answered(stage);
    }

    /**
     * The attack whose kill of {@code victim} is running and whose shields have answered already (the innermost), or
     * null: for a hook that also wants its death reason, killer or origin.
     * 其对 {@code victim} 的击杀正在执行、且护盾已作过答的那次攻击（取最内层），没有则为 null：供还需要其死因、凶手或来源位置的
     * 钩子使用。
     */
    public static @Nullable Attack answeredAttack(ServerPlayerEntity victim) {
        AttackFrames.Frame frame = AttackFrames.innermost(victim);
        return frame != null && frame.answered(Stage.SHIELDS) ? frame.attack() : null;
    }

    /**
     * The innermost attack open for {@code victim}, classic or landed, or null outside any. / 为 {@code victim} 打开的
     * 最内层攻击（原模式或已落下的），不在任何攻击之中时为 null。
     */
    public static @Nullable Attack current(ServerPlayerEntity victim) {
        AttackFrames.Frame frame = AttackFrames.innermost(victim);
        return frame == null ? null : frame.attack();
    }

    /**
     * For a landing only (the body-health pool): runs {@code kill} as the kill of {@code attack}, whose immunities have
     * answered and whose shields have too when {@code shieldsAnswered}. A condition's kill goes through
     * {@link #runWithoutShields} instead.
     * 仅供落点使用（部位血量池）：把 {@code kill} 作为 {@code attack} 的击杀来执行；其免疫已作答，{@code shieldsAnswered} 时护盾
     * 也已作答。伤病状态的击杀改走 {@link #runWithoutShields}。
     */
    public static void runAnswered(Attack attack, boolean shieldsAnswered, Runnable kill) {
        AttackFrames.Frame frame = AttackFrames.openLanding(attack, shieldsAnswered);
        try {
            kill.run();
        } finally {
            AttackFrames.close(frame);
        }
    }

    /**
     * For a landing only: runs {@code kill}, the kill of {@code cause}, a condition's damage (bleeding out), which is
     * no attack: no shield answers it while the immunities and every death-saver still do, as for any kill (owner
     * ruling 1, 2026-12-03, verbatim "不能" to "can shields save a player from bleeding out?"; the immunities were not
     * part of the question and keep answering such a kill as they did). The victim's next kill call is {@code cause}
     * declared, and a declared attack that is not offered to shields is not offered in that call either; the native
     * layers that stand down for an attack that ignores shields (Wathe's psycho armour, NoellesRoles' layers) do too.
     * 仅供落点使用：执行 {@code kill}，即 {@code cause}（伤病状态的伤害：流血至死）的击杀。它不是攻击：任何护盾都不对它作答，而免疫
     * 与每一项救死机制仍像对任何击杀一样作答（所有者裁决 1，2026-12-03，对“护盾能不能救流血至死的玩家？”的原话回答“不能”；免疫不在
     * 问题之内，照旧对这类击杀作答）。受害者的下一次击杀调用即被声明的 {@code cause}，而未交给护盾的声明攻击在该调用中同样不交给护盾；
     * 对无视护盾之攻击让位的原生护盾层（Wathe 的疯魔护甲、NoellesRoles 的护盾层）也一样。
     */
    public static void runWithoutShields(Attack cause, Runnable kill) {
        AttackFrames.Pending pending = AttackFrames.declare(cause);
        try {
            kill.run();
        } finally {
            AttackFrames.withdraw(pending);
        }
    }

    /**
     * For a wrap of {@code killPlayer} inside the core's own wrap: runs {@code kill}, the rest of the classic kill call
     * open for {@code victim}, as the kill of an attack that goes past every shield, the victim's side of
     * {@code ignoringShields} (a state of the victim under which no shield may save it): no shield rule is asked or
     * spent and the native layers stand down, exactly as for an attack declared so; every immunity and every
     * death-saver answers it as any kill. Unlike {@link #runAnswered} it pre-answers nothing of the immunity stage.
     * Outside a classic kill call of {@code victim} (no attack open, or the kill of a pool hit) it only runs
     * {@code kill}: keep such a victim off the pool with a {@link PoolExclusion}, so that both modes run the classic
     * call.
     * 供位于核心自身包装之内的 {@code killPlayer} 包装使用：把 {@code kill}（为 {@code victim} 打开的原模式击杀调用的其余部分）作为
     * 越过所有护盾的攻击的击杀来执行，即 {@code ignoringShields} 在受害者一侧的对应物（受害者处于任何护盾都不得救它的状态）：
     * 不询问、不消耗任何护盾规则，原生护盾层让位，与如此声明的攻击完全相同；每项免疫与每项救死机制像对待任何击杀一样作答。与
     * {@link #runAnswered} 不同，它不预先替免疫阶段作答。不在 {@code victim} 的原模式击杀调用之内时（没有打开的攻击，或处于血量池
     * 受击的击杀之中）只执行 {@code kill}：应以 {@link PoolExclusion} 让这类受害者不进入血量池，使两种模式执行的都是原模式调用。
     */
    public static void runPastShields(ServerPlayerEntity victim, Runnable kill) {
        AttackFrames.Frame frame = AttackFrames.innermost(victim);
        if (frame != null && frame.classic() != null) {
            frame.classic().goPastShields();
        }
        kill.run();
    }

    /**
     * For a landing only: opens the frame of {@link #runAnswered} for a kill somebody else makes later, until
     * {@link #close}. / 仅供落点使用：为他人稍后发起的击杀打开 {@link #runAnswered} 的帧，直到 {@link #close}。
     */
    public static Handle openAnswered(Attack attack, boolean shieldsAnswered) {
        return new Handle(AttackFrames.openLanding(attack, shieldsAnswered));
    }

    /**
     * Runs {@code kill}, the replay of {@code held}, an attack the immunity registered as {@code heldBy} held instead
     * of letting it land (the Charon's pardon window): its victim's next kill call, in either damage mode an ordinary
     * Wathe kill call, is that attack again (its pierce, its shield flags, its source) and asks no protection that has
     * answered it already: {@code heldBy} and every immunity registered before it stand down, the later immunities and
     * the shields answer as for any attack. {@code kill} is expected to be
     * {@code GameFunctions.killPlayer(held.victim(), …)}; nothing of {@code held} is settled again.
     * 执行 {@code kill}，即 {@code held} 的重放：{@code held} 是一次被以 {@code heldBy} 注册的免疫扣住、未让其落下的攻击（卡戎的宽恕
     * 窗口）。其受害者的下一次击杀调用（两种伤害模式下都是一次普通的 Wathe 击杀调用）就是这次攻击本身（其穿透、护盾标记与来源），
     * 并且不再询问已就它作过答的任何保护：{@code heldBy} 及其之前注册的每项免疫让位，之后的免疫与护盾照常作答。{@code kill} 应为
     * {@code GameFunctions.killPlayer(held.victim(), …)}；{@code held} 的任何后果都不会再结算一次。
     */
    public static void replayHeld(Attack held, Identifier heldBy, Runnable kill) {
        AttackFrames.Pending pending = AttackFrames.declare(held, heldBy);
        try {
            kill.run();
        } finally {
            AttackFrames.withdraw(pending);
        }
    }

    /** Closes a frame {@link #openAnswered} opened. / 关闭 {@link #openAnswered} 打开的帧。 */
    public static void close(Handle handle) {
        AttackFrames.close(handle.frame);
    }

    /** An open landing frame. / 一个打开的落点帧。 */
    public static final class Handle {
        private final AttackFrames.Frame frame;

        private Handle(AttackFrames.Frame frame) {
            this.frame = frame;
        }
    }
}
