package dev.caecorthus.sparkdlc.attack.api;

import dev.caecorthus.sparkdlc.attack.AttackFrames;
import dev.caecorthus.sparkdlc.attack.ClassicAttack;
import dev.caecorthus.sparkdlc.attack.DeathCauses;
import dev.caecorthus.sparkdlc.attack.ProtectionDispatch;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The one entry point of an attack: every weapon or role effect that hurts a player in a round builds one
 * {@link Attack} and calls {@link #strike}, which picks the landing, the only step that differs by mode. On the
 * body-health pool ({@link #landsOnPool}) the registered {@link PoolLanding} lands it; in classic mode the attack is
 * declared for its victim's next kill call and {@code kill} runs, where the core's outer kill wrap takes it up as that
 * call's attack. Either way the protections answer it once, in one order, and its consequences are settled once its
 * outcome is final ({@link Attack#settled}).
 *
 * 攻击唯一的入口：凡在对局中伤害玩家的武器或职业效果，都构造一个 {@link Attack} 并调用 {@link #strike}，由它选择落地方式——
 * 唯一按模式区分的一步。在部位血量池上（{@link #landsOnPool}）由已注册的 {@link PoolLanding} 让它落下；原模式下它被声明为其受害者
 * 下一次击杀调用的攻击并执行 {@code kill}，由核心最外层的击杀包装将其接为该调用的攻击。无论哪种，各项保护都按同一顺序只作答一次，
 * 结局确定后结算其后果（{@link Attack#settled}）。
 */
public final class Attacks {
    private static volatile @Nullable PoolLanding pool;
    private static final CopyOnWriteArrayList<Exclusion> EXCLUSIONS = new CopyOnWriteArrayList<>();
    private static boolean bootstrapped;

    private Attacks() {
    }

    private record Exclusion(Identifier id, PoolExclusion rule) {
    }

    /**
     * The core's own start-up: forgets a player's last death cause when Wathe resets the player. Called once.
     * 核心自身的启动步骤：Wathe 重置玩家时遗忘其最近一次死因。只调用一次。
     */
    public static synchronized void bootstrap() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;
        ResetPlayer.EVENT.register(DeathCauses::forget);
    }

    /** Registers the landing of health mode; once. / 注册血量模式的落点；只一次。 */
    public static synchronized void registerPoolLanding(PoolLanding landing) {
        if (pool != null) {
            throw new IllegalStateException("the pool landing is registered already");
        }
        pool = Objects.requireNonNull(landing, "landing");
    }

    /** Adds a rule that keeps some attacks off the pool. / 添加一条让某些攻击不进入血量池的规则。 */
    public static void registerPoolExclusion(Identifier id, PoolExclusion rule) {
        Objects.requireNonNull(id, "id");
        for (Exclusion exclusion : EXCLUSIONS) {
            if (exclusion.id().equals(id)) {
                throw new IllegalStateException("pool exclusion registered twice: " + id);
            }
        }
        EXCLUSIONS.add(new Exclusion(id, Objects.requireNonNull(rule, "rule")));
    }

    /**
     * Whether damage to {@code victim} goes to the body-health pool now: health mode is on and Wathe counts the player
     * as playing and alive (what the registered landing covers). / 此刻对 {@code victim} 的伤害是否计入部位血量池：血量模式
     * 已开启且 Wathe 认定该玩家在局中存活（即已注册的落点所覆盖的）。
     */
    public static boolean landsOnPool(ServerPlayerEntity victim) {
        PoolLanding landing = pool;
        return landing != null && landing.covers(victim);
    }

    /**
     * THE gate of an attack: {@link #landsOnPool(ServerPlayerEntity)} and no registered {@link PoolExclusion} keeps
     * this attack off the pool. / 攻击的<b>唯一</b>关口：{@link #landsOnPool(ServerPlayerEntity)}，且没有任何已注册的
     * {@link PoolExclusion} 让这次攻击不进入血量池。
     */
    public static boolean landsOnPool(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                      Identifier deathReason) {
        if (!landsOnPool(victim)) {
            return false;
        }
        for (Exclusion exclusion : EXCLUSIONS) {
            if (exclusion.rule().keepsOffPool(victim, killer, deathReason)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Strikes with {@code attack}; {@code kill} is the caller's own kill call for this victim, expected to be
     * {@code GameFunctions.killPlayer(victim, …, attack.killer(), attack.deathReason())} with these same objects, so
     * whatever wraps that call at the caller still wraps it. On the pool the landing runs it only when the hit is
     * lethal; in classic mode it runs at once, as the attack declared for the victim's next kill call. An
     * {@linkplain Attack#outright() outright} attack lands as in classic mode whatever the mode. Returns what became of
     * the attack; its consequences are settled before this returns.
     * 以 {@code attack} 出手；{@code kill} 是调用方针对这名受害者自己的击杀调用，应当是使用这同一组对象的
     * {@code GameFunctions.killPlayer(victim, …, attack.killer(), attack.deathReason())}，因此调用方那里包着该调用的一切仍然包着它。
     * 在血量池上由落点仅在受击致死时执行它；原模式下立即执行，作为为受害者下一次击杀调用声明的攻击。
     * {@linkplain Attack#outright() 直接击杀}的攻击无论何种模式都按原模式落下。返回这次攻击的结局；返回之前已结算其后果。
     */
    public static AttackOutcome strike(Attack attack, Runnable kill) {
        PoolLanding landing = pool;
        if (landing != null && !attack.outright()
                && landsOnPool(attack.victim(), attack.killer(), attack.deathReason())) {
            return landing.land(attack, kill);
        }
        AttackFrames.Pending pending = AttackFrames.declare(attack);
        try {
            kill.run();
        } finally {
            AttackFrames.withdraw(pending);
        }
        ClassicAttack taken = pending.taken();
        AttackOutcome outcome = taken == null ? AttackOutcome.VOIDED : taken.outcome();
        // A classic VOIDED with a taken attack is always its recorded stop (ClassicAttack#outcome): name it.
        // 已被接下的攻击在原模式下得到 VOIDED 时，必然来自其记录的挡下者（ClassicAttack#outcome）：告知其 id。
        ClassicAttack.Answered stop = taken == null ? null : taken.stoppedBy();
        if (outcome == AttackOutcome.VOIDED && stop != null && stop.stop() == ProtectionDispatch.Stop.VOIDED) {
            attack.voidedBy(stop.id());
        }
        attack.settled(outcome);
        return outcome;
    }
}
