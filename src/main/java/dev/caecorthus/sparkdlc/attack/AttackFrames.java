package dev.caecorthus.sparkdlc.attack;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The attacks open on this thread, innermost last: what {@link AttackScope} reads and what the core's outer kill wrap
 * ({@code mixin.attack.GameFunctionsAttackMixin}) and the landings write. Two kinds of frame: a classic attack, open for
 * exactly as long as its {@code killPlayer} call runs, whose stages are answered hook by hook during that call; and a
 * landing frame, open around the kill of an attack whose stages a landing has already answered as a whole (the kill of
 * a lethal pool hit), inside which the outer wrap only passes through. Also the attacks declared for the victim's next
 * kill call that the outer wrap has not taken yet: a classic {@code Attacks.strike}'s, a condition's kill (not offered
 * to shields), the replay of a held attack. Server thread only;
 * frames of different victims nest freely, and a deferred landing frame may be closed out of order.
 * 本线程上打开的攻击，最内层在后：{@link AttackScope} 读取它，核心最外层的击杀包装（{@code mixin.attack.GameFunctionsAttackMixin}）
 * 与各落点写入它。两种帧：原模式攻击帧，恰在其 {@code killPlayer} 调用执行期间打开，各阶段由钩子在调用中逐个作答；落点帧，
 * 在落点已整体作答过各阶段的攻击的击杀外围打开（致死的血量池受击的击杀），最外层包装在其中只做透传。另有为受害者下一次击杀
 * 调用声明、而最外层包装尚未取走的攻击：原模式 {@code Attacks.strike} 的、伤病状态的击杀（不交给护盾）、被扣住攻击的重放。仅服务端线程；不同受害者的帧可自由嵌套，推迟
 * 结算的落点帧可以乱序关闭。
 */
public final class AttackFrames {
    private static final ThreadLocal<List<Frame>> FRAMES = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<List<Pending>> PENDING = ThreadLocal.withInitial(ArrayList::new);

    private AttackFrames() {
    }

    /** One open attack. / 一次打开的攻击。 */
    public static final class Frame {
        private final Attack attack;
        private final @Nullable ClassicAttack classic;
        private final boolean shieldsAnswered;

        private Frame(Attack attack, @Nullable ClassicAttack classic, boolean shieldsAnswered) {
            this.attack = attack;
            this.classic = classic;
            this.shieldsAnswered = shieldsAnswered;
        }

        public Attack attack() {
            return attack;
        }

        /** The classic attack of a classic frame, null for a landing frame. / 原模式帧的原模式攻击；落点帧为 null。 */
        public @Nullable ClassicAttack classic() {
            return classic;
        }

        /** Whether a landing has answered this attack's stages already. / 落点是否已就这次攻击的各阶段作答。 */
        public boolean landing() {
            return classic == null;
        }

        /**
         * Whether {@code stage} has been answered for this attack as a whole: on a landing frame the immunities always,
         * the shields when they were asked; never on a classic frame, whose hooks answer one by one.
         * {@code stage} 是否已就这次攻击整体作答：落点帧上免疫总是，护盾在被询问过时；原模式帧上从不，那里的钩子逐个作答。
         */
        public boolean answered(AttackScope.Stage stage) {
            return classic == null && (stage == AttackScope.Stage.IMMUNITIES || shieldsAnswered);
        }
    }

    /**
     * An attack a classic strike declared for its kill call, or the replay of a held attack
     * ({@code AttackScope.replayHeld}), which also names the immunity that held it.
     * 原模式出手为其击杀调用声明的攻击，或被扣住的攻击的重放（{@code AttackScope.replayHeld}），后者还指明扣住它的那项免疫。
     */
    public static final class Pending {
        private final Attack declared;
        private final @Nullable Identifier answeredThrough;
        private @Nullable ClassicAttack taken;

        private Pending(Attack declared, @Nullable Identifier answeredThrough) {
            this.declared = declared;
            this.answeredThrough = answeredThrough;
        }

        public Attack declared() {
            return declared;
        }

        /**
         * For a replay, the immunity that held the attack: it and every immunity registered before it have answered
         * already. Null for an ordinary declaration. / 对于重放，扣住这次攻击的免疫：它及其之前注册的每项免疫都已作答。
         * 普通声明为 null。
         */
        public @Nullable Identifier answeredThrough() {
            return answeredThrough;
        }

        /** The classic attack the outer wrap opened for it, or null if its kill call never came. / 最外层包装为它打开的原模式攻击；击杀调用始终未到时为 null。 */
        public @Nullable ClassicAttack taken() {
            return taken;
        }
    }

    /** Opens a classic frame. / 打开一个原模式帧。 */
    public static Frame openClassic(ClassicAttack attack) {
        Frame frame = new Frame(attack, attack, false);
        FRAMES.get().add(frame);
        return frame;
    }

    /** Opens a landing frame. / 打开一个落点帧。 */
    public static Frame openLanding(Attack attack, boolean shieldsAnswered) {
        Frame frame = new Frame(attack, null, shieldsAnswered);
        FRAMES.get().add(frame);
        return frame;
    }

    /** Closes {@code frame}, wherever it is in the stack. / 关闭 {@code frame}，无论它在栈中何处。 */
    public static void close(Frame frame) {
        List<Frame> frames = FRAMES.get();
        for (int index = frames.size() - 1; index >= 0; index--) {
            if (frames.get(index) == frame) {
                frames.remove(index);
                return;
            }
        }
    }

    /** The innermost frame open for {@code victim}, or null. / 为 {@code victim} 打开的最内层帧；没有则为 null。 */
    public static @Nullable Frame innermost(ServerPlayerEntity victim) {
        List<Frame> frames = FRAMES.get();
        for (int index = frames.size() - 1; index >= 0; index--) {
            if (frames.get(index).attack.victim() == victim) {
                return frames.get(index);
            }
        }
        return null;
    }

    /** Declares {@code attack} for the next kill call of its victim. / 为其受害者的下一次击杀调用声明 {@code attack}。 */
    public static Pending declare(Attack attack) {
        return declare(attack, null);
    }

    /**
     * Declares {@code attack} for the next kill call of its victim, as the replay of a held attack whose immunities
     * through {@code answeredThrough} have answered (null: an ordinary declaration). / 为其受害者的下一次击杀调用声明
     * {@code attack}，作为被扣住攻击的重放，其截至 {@code answeredThrough} 的免疫均已作答（null：普通声明）。
     */
    public static Pending declare(Attack attack, @Nullable Identifier answeredThrough) {
        Pending pending = new Pending(attack, answeredThrough);
        PENDING.get().add(pending);
        return pending;
    }

    /** Withdraws a declaration, taken or not. / 撤回一项声明，无论是否已被取走。 */
    public static void withdraw(Pending pending) {
        List<Pending> list = PENDING.get();
        for (int index = list.size() - 1; index >= 0; index--) {
            if (list.get(index) == pending) {
                list.remove(index);
                return;
            }
        }
    }

    /**
     * The innermost declaration for {@code victim} that no kill call has taken yet, or null. / 为 {@code victim} 声明、
     * 尚未被任何击杀调用取走的最内层声明；没有则为 null。
     */
    public static @Nullable Pending untaken(ServerPlayerEntity victim) {
        List<Pending> list = PENDING.get();
        for (int index = list.size() - 1; index >= 0; index--) {
            Pending pending = list.get(index);
            if (pending.taken == null && pending.declared.victim() == victim) {
                return pending;
            }
        }
        return null;
    }

    /** Marks {@code pending} taken by {@code attack}. / 标记 {@code pending} 已被 {@code attack} 取走。 */
    public static void take(Pending pending, ClassicAttack attack) {
        pending.taken = attack;
    }
}
