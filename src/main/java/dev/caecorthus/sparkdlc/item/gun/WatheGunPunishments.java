package dev.caecorthus.sparkdlc.item.gun;

import dev.caecorthus.sparkdlc.health.BodyHitOutcome;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.Scheduler;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Wathe's innocent-shot punishment of a revolver shot, deferred until the shot's victim is known to have died, where
 * the body-health pool takes the shot (owner 2026-11-30: a friendly-fire punishment follows a real death, never a
 * wound, an absorbed or a voided hit). {@code mixin.item.gun.GunShootPayloadPunishmentMixin} feeds it from inside
 * {@code GunShootPayload.Receiver.receive}.
 *
 * <p>Wathe decides the punishment before its target kill: a listener's custom punishment, queued for 4 ticks
 * later; else, for an innocent shooter, a backfire roll that kills the shooter instead of the target; else the gun
 * drop (and, with {@code KILL_SHOOTER}, the {@code wathe:shot_innocent} death) queued for 4 ticks later. For a shot
 * the pool takes ({@link GunBodyShot#poolApplies} at {@code ShouldPunishGunShooter}) this class holds all of it
 * back: the backfire chance reads as never (the target is always shot) and the queued tasks are kept, not queued.
 * When the receiver returns, if the victim died of the shot ({@code BodyHitOutcome.victimDied}) the punishment
 * Wathe decided is carried out: an innocent shooter rolls the backfire with the same chance and, on a backfire, dies
 * of {@code wathe:gun_backfire} (and nothing else is queued, as in Wathe); otherwise every held task is queued with
 * its own delay. A shooter whose victim lived pays nothing then; but when the shot landed and the victim later dies
 * of the bleeding it caused, credited to the shooter, that same held punishment is carried out at that death (owner
 * 2026-12-02, {@code BodyConditions.oweOnBleedOut}): the backfire roll with the chance read at the shot, else the
 * held tasks with their delays, exactly what an instant kill does, on a shooter who is still playing and alive
 * (a dead shooter has nothing left to pay, and its gun is already on the floor). Wathe's own gun-drop task does
 * nothing for a shooter who carries no gun any more, late as at once. Every decision on the way (Saint, Judge, Dominator, the
 * faction adapter, the Effective trait) is Wathe's as before: they decide what is held. Wathe's passenger mood cost
 * after the target kill follows the death in the same way ({@link #sparesMoodCost}). With the pool not taking the
 * shot (health mode off, a victim outside the round, a crow stand-in, a Saint's shot) nothing is held and Wathe acts
 * as ever.</p>
 *
 * 部位血量池接下一枪时，Wathe 对左轮误伤好人的惩罚推迟到确认这一枪的受害者已死亡之后（所有者 2026-11-30：误伤惩罚只跟随真实
 * 死亡，从不跟随伤势、被吸收或被判无效的受击）。由 {@code mixin.item.gun.GunShootPayloadPunishmentMixin} 在
 * {@code GunShootPayload.Receiver.receive} 内部提供信息。
 *
 * <p>Wathe 在目标击杀之前决定惩罚：监听器的自定义惩罚，排在 4 刻之后；否则对好人射手掷走火骰，走火时射手代替目标死亡；否则
 * 把缴枪（以及 {@code KILL_SHOOTER} 时的 {@code wathe:shot_innocent} 死亡）排在 4 刻之后。对血量池接下的一枪（在
 * {@code ShouldPunishGunShooter} 处 {@link GunBodyShot#poolApplies}），本类把这些全部扣下：走火概率读作“永不”（目标总会被
 * 射中），排队的任务被保留而不入队。接收器返回时，若受害者因这一枪而死（{@code BodyHitOutcome.victimDied}），就执行 Wathe 所
 * 决定的惩罚：好人射手以同样的概率掷走火骰，走火则死于 {@code wathe:gun_backfire}（且与 Wathe 一样不再排入其他任务）；否则每个
 * 被扣下的任务按各自的延迟入队。受害者存活时射手当时什么都不付出；但这一枪已经落下、而受害者之后因它引发的出血而死并记在射手
 * 名下时，被扣下的同一份惩罚在那次死亡时执行（所有者 2026-12-02，{@code BodyConditions.oweOnBleedOut}）：以开枪时读到的概率
 * 掷走火骰，否则把被扣下的任务按各自的延迟入队，与当场击杀完全相同，且只作用于仍在局中存活的射手（已死的射手没有什么可付的，
 * 他的枪也已掉在地上）。Wathe 自己的缴枪任务对已不再带枪的射手什么都不做，迟到时与当场一样。途中的每项判定（圣徒、法官、
 * 支配者、阵营适配器、有效词条）都与
 * 以往一样属于 Wathe：它们决定被扣下的是什么。Wathe 在目标击杀之后的乘客理智扣减同样跟随死亡（{@link #sparesMoodCost}）。血量池
 * 不接这一枪时（血量模式关闭、受害者不在对局中、乌鸦替身、圣徒的一枪），什么都不扣，Wathe 一如既往。</p>
 */
public final class WatheGunPunishments {
    private static final ThreadLocal<ArrayDeque<Frame>> FRAMES = ThreadLocal.withInitial(ArrayDeque::new);

    private WatheGunPunishments() {
    }

    /**
     * Opens the frame of one {@code receive} call of {@code shooter} for the payload's raw {@code targetId}; the
     * caller closes it with {@link #close}. / 为 {@code shooter} 的一次 {@code receive} 调用打开帧（载荷的原始目标为
     * {@code targetId}）；调用方以 {@link #close} 关闭。
     */
    public static Frame open(ServerPlayerEntity shooter, int targetId) {
        Frame frame = new Frame(shooter, targetId);
        FRAMES.get().push(frame);
        return frame;
    }

    /**
     * Closes {@code frame} and, when the receiver returned normally ({@code settle}), carries out the held
     * punishment if the victim died (class comment). / 关闭 {@code frame}；接收器正常返回时（{@code settle}），若受害者已死亡，
     * 就执行被扣下的惩罚（见类注释）。
     */
    public static void close(Frame frame, boolean settle) {
        ArrayDeque<Frame> frames = FRAMES.get();
        frames.remove(frame);
        if (frames.isEmpty()) {
            FRAMES.remove();
        }
        if (settle) {
            frame.settle();
        }
    }

    /**
     * At {@code ShouldPunishGunShooter}: the receiver's target is {@code target}; from here on the punishment of
     * this shot is held when the pool takes it. / 在 {@code ShouldPunishGunShooter} 处：接收器的目标是 {@code target}；
     * 从此刻起，血量池接下这一枪时它的惩罚被扣下。
     */
    public static void aimedAt(PlayerEntity target) {
        Frame frame = FRAMES.get().peek();
        if (frame != null && target instanceof ServerPlayerEntity victim) {
            frame.target = victim;
            // The receiver's target kill names wathe:gun_shot. / 接收器的目标击杀给出 wathe:gun_shot。
            frame.deferring = GunBodyShot.poolApplies(victim, frame.shooter, GameConstants.DeathReasons.GUN,
                    GunBodyShot.isStandIn(frame.shooter, frame.targetId, victim));
        }
    }

    /**
     * Whether Wathe's passenger mood cost after the target kill ({@code -0.35} for an innocent shooter who is neither
     * Vigilante nor Veteran) is spared: the pool took the shot and its victim did not die of it. Wathe takes that
     * cost once per shot that hits, every shot having been a kill; on the pool a kill takes several shots, so the
     * cost follows the death, as the mod treats it everywhere (a per-kill cost: the Knight's and the Judge's gun
     * hooks), and a wound, an absorbed or a voided hit costs no mood (owner 2026-11-30 rule for kill-dependent
     * effects). / Wathe 在目标击杀之后的乘客理智扣减（既非义警也非老兵的好人射手 {@code -0.35}）是否免除：血量池接下了这一枪
     * 且受害者没有因它而死。Wathe 对每一枪命中扣一次，因为每一枪命中都是一次击杀；在血量池上击杀需要数枪，因此这一扣减跟随
     * 死亡——本模组处处都把它当作每次击杀的代价（骑士与法官的枪械钩子）——伤势、被吸收或被判无效的受击都不扣理智（所有者
     * 2026-11-30 关于依赖击杀的效果的规则）。
     */
    public static boolean sparesMoodCost() {
        Frame frame = FRAMES.get().peek();
        return frame != null && frame.deferring
                && (frame.target == null || frame.outcome == null || !frame.outcome.victimDied(frame.target));
    }

    /**
     * Wathe's backfire chance as the receiver reads it: never ({@code -Infinity}) while the punishment is held, the
     * real chance being kept for the settlement. / 接收器读到的 Wathe 走火概率：惩罚被扣下时为“永不”
     * （{@code -Infinity}），真实概率留到结算时使用。
     */
    public static float backfireChance(float chance) {
        Frame frame = FRAMES.get().peek();
        if (frame == null || !frame.deferring) {
            return chance;
        }
        frame.backfireChance = chance;
        return Float.NEGATIVE_INFINITY;
    }

    /**
     * A punishment task the receiver queues on Wathe's {@code Scheduler}: true when it is held (do not queue it),
     * false when the receiver queues it as ever. / 接收器排入 Wathe {@code Scheduler} 的惩罚任务：被扣下时返回 true（不要
     * 入队），否则返回 false，由接收器照常入队。
     */
    public static boolean hold(Runnable task, int delay) {
        Frame frame = FRAMES.get().peek();
        if (frame == null || !frame.deferring) {
            return false;
        }
        frame.held.add(new Held(task, delay));
        return true;
    }

    /** What became of the shot at {@code victim} ({@link GunBodyShot#land}). / 射向 {@code victim} 的一枪的结局。 */
    static void landed(ServerPlayerEntity victim, BodyHitOutcome outcome) {
        Frame frame = FRAMES.get().peek();
        if (frame != null && frame.target == victim) {
            frame.outcome = outcome;
        }
    }

    /** One {@code receive} call. / 一次 {@code receive} 调用。 */
    public static final class Frame {
        private final ServerPlayerEntity shooter;
        private final int targetId;
        private final List<Held> held = new ArrayList<>(2);
        private @Nullable ServerPlayerEntity target;
        private boolean deferring;
        private @Nullable Float backfireChance;
        private @Nullable BodyHitOutcome outcome;

        private Frame(ServerPlayerEntity shooter, int targetId) {
            this.shooter = shooter;
            this.targetId = targetId;
        }

        private void settle() {
            if (!deferring || target == null || outcome == null) {
                return;
            }
            if (backfireChance == null && held.isEmpty()) {
                // Wathe decided no punishment for this shot. / Wathe 没有为这一枪决定任何惩罚。
                return;
            }
            // Owner 2026-12-02: a victim the shot only wounded and who bleeds out of it costs the same, at that death.
            // 所有者 2026-12-02：只被这一枪打伤、之后因它流血而死的受害者，在那次死亡时让射手付出同样的代价。
            if (outcome.victimDied(target)) {
                carryOut();
            } else if (outcome.landed()) {
                BodyConditions.oweOnBleedOut(shooter, target, () -> {
                    // A dead shooter has nothing left to pay. / 已死的射手没有什么可付的。
                    if (GameFunctions.isPlayerPlayingAndAlive(shooter)) {
                        carryOut();
                    }
                });
            }
        }

        private void carryOut() {
            if (backfireChance != null && shooter.getRandom().nextFloat() <= backfireChance) {
                // A shooter the target's kill already took is not killed again (KillPlayer.BEFORE would still be asked).
                // 已被目标的击杀带走的射手不再被击杀一次（否则 KillPlayer.BEFORE 仍会被询问）。
                if (GameFunctions.isPlayerPlayingAndAlive(shooter)) {
                    GameFunctions.killPlayer(shooter, true, shooter, GameConstants.DeathReasons.GUN_BACKFIRE);
                }
                return;
            }
            for (Held task : held) {
                Scheduler.schedule(task.task(), task.delay());
            }
        }
    }

    private record Held(Runnable task, int delay) {
    }
}
