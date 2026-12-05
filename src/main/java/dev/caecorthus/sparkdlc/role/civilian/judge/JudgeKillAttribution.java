package dev.caecorthus.sparkdlc.role.civilian.judge;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroVictimFeignService;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Narrow synchronous cause bridge; queued work must retain its own UUID. / 同步归属桥；异步任务自行保存 UUID。 */
public final class JudgeKillAttribution {
    /**
     * The sentence as a protection (an immunity, attacker-side). Not saved, not on the wire.
     * 判决作为一项保护（免疫，作用于攻击方）。不保存，也不上线路。
     */
    public static final Identifier SENTENCE_PROTECTION = SparkDLC.id("judge_sentence");

    private static final JudgeAttributionScope<ServerWorld> CAUSES = new JudgeAttributionScope<>();
    private static final ThreadLocal<Attempt> ATTEMPTS = new ThreadLocal<>();

    private JudgeKillAttribution() {}

    /** Restores the previous world/cause even on cancellation or exceptions. / 取消或异常也恢复原世界与归属。 */
    public static void runWith(ServerWorld world, UUID responsible, Runnable action) {
        CAUSES.runWith(world, responsible, action);
    }

    /**
     * Runs the kill {@code action} as the attempt of its responsible player (the open cause, else {@code killer}), for
     * {@link #committed} and the readers of {@link #attemptResponsible}. The sentence has been asked before
     * ({@link #answer}, through the classic adapter in {@code JudgeKillCompletionMixin}).
     * 以责任人（打开的归因，否则 {@code killer}）的尝试身份执行击杀 {@code action}，供 {@link #committed} 与
     * {@link #attemptResponsible} 的读取方使用。判决已在此之前询问过（{@link #answer}，由 {@code JudgeKillCompletionMixin} 经原模式
     * 适配器询问）。
     */
    public static void attempt(ServerPlayerEntity victim, ServerPlayerEntity killer, Runnable action) {
        ServerWorld world = victim.getServerWorld();
        UUID responsible = responsible(world, killer);

        Attempt previous = ATTEMPTS.get();
        ATTEMPTS.set(new Attempt(world, responsible, victim.getUuid()));
        try {
            // A null-killer death nested in AFTER may be administrative (e.g. Shadow bond), not this cause.
            // AFTER 内嵌的无凶手死亡可能是机制清理，不能继承外层凶手。
            runWith(world, null, action);
        } finally {
            if (previous == null) ATTEMPTS.remove();
            else ATTEMPTS.set(previous);
        }
    }

    /**
     * The sentence as an immunity, attacker-side, the same in both damage modes ({@code SparkDLC#registerProtections}):
     * an attack whose responsible player is sentenced is voided. The responsible player is the open cause, else the
     * attack's killer, else the actor the vanilla twin reads from the damage source
     * ({@link JudgeVanillaDamage#actor(ServerPlayerEntity, DamageSource)}: a projectile's owner, a proven train fall), so
     * a sentenced player can no longer wound where the vanilla twin only guarded the last point of vanilla health. A
     * classic kill call that names no killer carries a generic source, from which no actor is read: the cause decides, as
     * it always did. On the pool the landing asks it before the hit lands; in classic mode the Judge's wrap
     * ({@code JudgeKillCompletionMixin}, the innermost wrap) asks it through {@code ClassicProtection}.
     * 判决作为一项作用于攻击方的免疫，两种伤害模式相同（{@code SparkDLC#registerProtections}）：责任人处于判决中的攻击判为无效。
     * 责任人依次取打开的归因、攻击的凶手、原版分支从伤害来源读出的行为者
     * （{@link JudgeVanillaDamage#actor(ServerPlayerEntity, DamageSource)}：投射物的主人、已证实的坠车），因此被判决者再也无法
     * 造成伤势；原版分支只守住原版血量的最后一点。未指明凶手的原模式击杀调用带的是通用来源，读不出行为者：一如既往由归因决定。
     * 血量池在受击落下前询问它；原模式下由法官的包装（{@code JudgeKillCompletionMixin}，最内层包装）经 {@code ClassicProtection}
     * 询问它。
     */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        ServerWorld world = victim.getServerWorld();
        UUID responsible = responsible(world, attack.killer());
        if (responsible == null) {
            responsible = JudgeVanillaDamage.actor(victim, attack.source());
        }
        return refuses(world, responsible, victim) ? ProtectionAnswer.voided() : ProtectionAnswer.pass();
    }

    /** The open cause, else the killer. / 打开的归因，否则为凶手。 */
    private static @Nullable UUID responsible(ServerWorld world, @Nullable ServerPlayerEntity killer) {
        UUID cause = CAUSES.actor(world);
        return cause != null ? cause : killer == null ? null : killer.getUuid();
    }

    /** Whether {@code responsible}'s sentence refuses this attempt on {@code victim}. / {@code responsible} 的判决是否拒绝这次针对 {@code victim} 的尝试。 */
    private static boolean refuses(ServerWorld world, @Nullable UUID responsible, ServerPlayerEntity victim) {
        // 二阶堂希罗's settlement replay is a kill that committed before any sentence could matter: never refused here.
        // 二阶堂希罗的结算重放是在任何判决生效之前就已落定的击杀：此处绝不拒绝。
        return !HiroVictimFeignService.isSettling(victim)
                && JudgeRuntime.blocksKill(world, responsible, victim.getUuid());
    }

    /** Called only after Wathe changes the alive ledger to dead. / 仅在 Wathe 真正提交死亡后调用。 */
    public static void committed(ServerPlayerEntity victim) {
        Attempt attempt = ATTEMPTS.get();
        if (attempt == null || attempt.committed || attempt.world != victim.getServerWorld()
                || !attempt.victim.equals(victim.getUuid())) return;
        attempt.committed = true;
        JudgeRuntime.recordKill(attempt.world, attempt.actor, attempt.victim);
        JudgeTrainFallAttribution.superseded(victim);
    }

    /**
     * Read-only: the responsible UUID (cause, else killer) of this victim's committed kill still on the stack, e.g.
     * inside {@code KillPlayer.AFTER}; null otherwise. The cause scope itself is masked during the kill, so callers
     * must read this instead. Never changes Judge state.
     * 只读：该受害者仍在调用栈中、且已提交的击杀的责任人（归因优先，否则凶手），例如在
     * {@code KillPlayer.AFTER} 内；否则为 null。击杀期间归因作用域已被屏蔽，因此调用方须读此方法。不改变法官状态。
     */
    public static @Nullable UUID committedResponsible(ServerPlayerEntity victim) {
        Attempt attempt = ATTEMPTS.get();
        if (attempt == null || !attempt.committed || attempt.world != victim.getServerWorld()
                || !attempt.victim.equals(victim.getUuid())) return null;
        return attempt.actor;
    }

    /**
     * Read-only: the responsible UUID (cause, else killer) of this victim's kill attempt still on the stack, whether
     * or not it has committed yet; null otherwise. For hooks inside {@code killPlayer} that run before the death commits
     * (二阶堂希罗's 死亡回归 at HEAD and at the commit point). Never changes Judge state.
     * 只读：该受害者仍在调用栈中的击杀尝试的责任人（归因优先，否则凶手），无论是否已提交；否则为 null。供
     * {@code killPlayer} 内早于死亡提交运行的钩子使用（二阶堂希罗「死亡回归」的 HEAD 与提交点）。不改变法官状态。
     */
    public static @Nullable UUID attemptResponsible(ServerPlayerEntity victim) {
        Attempt attempt = ATTEMPTS.get();
        if (attempt == null || attempt.world != victim.getServerWorld()
                || !attempt.victim.equals(victim.getUuid())) return null;
        return attempt.actor;
    }

    private static final class Attempt {
        private final ServerWorld world;
        private final UUID actor;
        private final UUID victim;
        private boolean committed;

        private Attempt(ServerWorld world, UUID actor, UUID victim) {
            this.world = world;
            this.actor = actor;
            this.victim = victim;
        }
    }
}
