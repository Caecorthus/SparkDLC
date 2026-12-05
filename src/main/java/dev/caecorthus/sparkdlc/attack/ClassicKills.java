package dev.caecorthus.sparkdlc.attack;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * What the core's outer kill wrap ({@code mixin.attack.GameFunctionsAttackMixin}, the outermost {@code @WrapMethod} on
 * Wathe's five-argument {@code killPlayer}) does around every kill call:
 * <ul>
 *     <li>inside the kill of an attack a landing has already answered (a lethal pool hit), it only passes through: the
 *     protections have had their one ask;</li>
 *     <li>otherwise it opens the classic attack of this call ({@link ClassicAttack#open}: the one declared for this
 *     victim's next kill call (a classic {@code Attacks.strike}'s, a condition's kill, which is not offered to shields:
 *     owner ruling 1, 2026-12-03; a held attack's replay), else an implicit one), runs the call inside its frame and
 *     closes it; when a shield took the attack whole and a registered {@code AttackRepeat} says so (never for the
 *     repeat itself), it runs the call once more as a new attack;</li>
 *     <li>either way, the death cause is resolved inside the call and kept when the call committed the death
 *     ({@link DeathCause#last}).</li>
 * </ul>
 *
 * 核心最外层击杀包装（{@code mixin.attack.GameFunctionsAttackMixin}，Wathe 五参 {@code killPlayer} 上最外层的
 * {@code @WrapMethod}）在每次击杀调用外围所做的事：在落点已作答的攻击的击杀之内（致死的血量池受击）只做透传——各项保护已经问过
 * 一次；否则打开这次调用的原模式攻击（{@link ClassicAttack#open}：为该受害者下一次击杀调用声明的那次——原模式 {@code Attacks.strike}
 * 的、伤病状态的击杀（不交给护盾：所有者裁决 1，2026-12-03）、被扣住攻击的重放——否则隐式构造），在其帧内执行调用后关闭；当护盾整个接下了这次攻击、且某条
 * 已注册的 {@code AttackRepeat} 这样说时（重复的那一次本身从不重复），作为一次新攻击再执行一次调用；无论哪种情况，死因都在调用
 * 之内解析，调用落定了死亡时保存下来（{@link DeathCause#last}）。
 */
public final class ClassicKills {
    /** True while a repeated classic attack runs, so the repeat is never repeated. / 重复的原模式攻击执行期间为真。 */
    private static final ThreadLocal<Boolean> REPEATING = ThreadLocal.withInitial(() -> false);

    private ClassicKills() {
    }

    /** See the class comment; {@code kill} is the wrapped call. / 见类注释；{@code kill} 即被包装的调用。 */
    public static void run(@Nullable ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                           @Nullable Identifier reason, boolean force, Runnable kill) {
        if (victim == null || reason == null) {
            kill.run();
            return;
        }
        boolean wasAlive = GameFunctions.isPlayerPlayingAndAlive(victim);
        AttackFrames.Frame inner = AttackFrames.innermost(victim);
        if (inner != null && inner.landing()) {
            DeathCause cause = DeathCause.of(victim, reason);
            kill.run();
            DeathCauses.recordIfCommitted(victim, wasAlive, cause);
            return;
        }
        AttackFrames.Pending pending = AttackFrames.untaken(victim);
        Attack declared = pending == null ? null : pending.declared();
        Identifier answeredThrough = pending == null ? null : pending.answeredThrough();
        ClassicAttack attack = ClassicAttack.open(victim, killer, reason, force, declared, answeredThrough);
        if (pending != null) {
            AttackFrames.take(pending, attack);
        }
        runOnce(attack, wasAlive, kill);
        if (attack.shieldTookWhole() && !REPEATING.get() && GameFunctions.isPlayerPlayingAndAlive(victim)
                && Protections.repeats(attack)) {
            REPEATING.set(true);
            try {
                ClassicAttack again = ClassicAttack.open(victim, killer, reason, force, declared, answeredThrough);
                attack.repeatedBy(again);
                runOnce(again, true, kill);
            } finally {
                REPEATING.set(false);
            }
        }
    }

    private static void runOnce(ClassicAttack attack, boolean wasAlive, Runnable kill) {
        ServerPlayerEntity victim = attack.victim();
        AttackFrames.Frame frame = AttackFrames.openClassic(attack);
        DeathCause cause;
        try {
            cause = DeathCause.of(victim, attack.deathReason());
            kill.run();
        } finally {
            AttackFrames.close(frame);
        }
        attack.finish(wasAlive && !GameFunctions.isPlayerPlayingAndAlive(victim));
        DeathCauses.recordIfCommitted(victim, wasAlive, cause);
    }
}
