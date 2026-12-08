/*
 * Derived from StarRailExpress RivalBladesClientState at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.rivallongblade;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesCombatFxS2CPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Util;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client animation clocks of the Rival Longblade, per player UUID: the 240 ms swing of a combo step or heavy strike,
 * the 400 ms dodge roll, and the local player's two predictions (the optimistic swing on a left click and the guard
 * raised on a right click before the server confirms the use). Client thread only; wall-clock milliseconds, as in
 * StarRailExpress, so a swing keeps its length whatever the tick rate. Everything is dropped when the client world
 * changes (a new world, a disconnect) the next time any entry point here runs.
 *
 * <p>The one entry of the CombatFx receiver is {@link #onCombatFx}; this class registers no receiver itself.</p>
 *
 * 对立长刀的客户端动画计时，按玩家 UUID 记录：连招或破阵重击的 240 毫秒挥刀、400 毫秒闪避翻滚，以及本机玩家的两种预判（左键的
 * 乐观挥刀与右键在服务端确认使用前抬起的格挡）。仅客户端线程；与 StarRailExpress 一样使用毫秒墙钟，挥刀时长不受刻速影响。客户端
 * 世界变化（新世界、断开连接）后，下一次调用这里的任一入口时全部清空。
 *
 * <p>CombatFx 接收器唯一要调用的入口是 {@link #onCombatFx}；本类自身不注册任何接收器。</p>
 */
public final class RivalLongbladeAnimations {
    public static final long SWING_MILLIS = 240L;
    public static final long ROLL_MILLIS = 400L;
    /** Predicted guard: held this long after the right click, raised over the first 120 ms. / 预判格挡时长与抬手时长。 */
    public static final long PREDICTED_GUARD_MILLIS = 500L;
    public static final long PREDICTED_GUARD_RAISE_MILLIS = 120L;
    /**
     * A server combo FX for the local player that arrives this soon after an unconfirmed optimistic swing is that same
     * swing: it corrects the move, it does not start a second one.
     * 本机乐观挥刀后这段时间内到达的服务端连招特效视为同一次挥刀：只更正招式，不再起第二次。
     */
    static final long OPTIMISTIC_CONFIRM_MILLIS = 600L;

    private record Swing(int move, long startMillis) {
    }

    private record Roll(long startMillis, float dirX, float dirZ) {
    }

    private static final Map<UUID, Swing> SWINGS = new HashMap<>();
    private static final Map<UUID, Roll> ROLLS = new HashMap<>();
    private static long optimisticStartMillis = Long.MIN_VALUE;
    private static boolean optimisticPending;
    private static long predictedGuardUntilMillis;
    /** Weak, so a world left behind by a disconnect is not kept alive here. / 弱引用，断开后留下的世界不会被这里留住。 */
    private static WeakReference<ClientWorld> world = new WeakReference<>(null);

    private RivalLongbladeAnimations() {
    }

    /**
     * The hook of the CombatFx S2C receiver (client thread): a combo step or heavy strike ({@code fxType <= FX_HEAVY})
     * starts the actor's 240 ms swing of that move, {@code FX_DODGE} the actor's 400 ms roll along {@code dir}; the
     * other types animate nothing here. A combo FX of the local player that answers a pending optimistic swing only
     * corrects its move.
     * CombatFx S2C 接收器的钩子（客户端线程）：连招段或破阵重击（{@code fxType <= FX_HEAVY}）为施放者开始该招式 240 毫秒的挥刀，
     * {@code FX_DODGE} 开始其沿 {@code dir} 的 400 毫秒翻滚；其余类型在这里不播放动画。本机玩家的连招特效若对应一次待确认的乐观挥刀，
     * 只更正其招式。
     */
    public static void onCombatFx(RivalBladesCombatFxS2CPayload payload) {
        syncWorld();
        int type = payload.fxType();
        UUID actor = payload.actor();
        long now = Util.getMeasuringTimeMs();
        if (type >= RivalBladesCombatFxS2CPayload.FX_SWEEP && type <= RivalBladesCombatFxS2CPayload.FX_HEAVY) {
            if (type != RivalBladesCombatFxS2CPayload.FX_HEAVY && isLocal(actor) && optimisticPending
                    && now - optimisticStartMillis < OPTIMISTIC_CONFIRM_MILLIS) {
                optimisticPending = false;
                Swing running = SWINGS.get(actor);
                if (running != null && now - running.startMillis() < SWING_MILLIS) {
                    if (running.move() != type) {
                        SWINGS.put(actor, new Swing(type, running.startMillis()));
                    }
                    return;
                }
                // The optimistic swing has already ended (a slow round trip): this FX is that swing, nothing to replay.
                // 乐观挥刀已经播完（往返较慢）：这条特效就是那次挥刀，不再重播。
                return;
            }
            SWINGS.put(actor, new Swing(type, now));
        } else if (type == RivalBladesCombatFxS2CPayload.FX_DODGE) {
            Vec3d dir = payload.dir();
            ROLLS.put(actor, new Roll(now, (float) dir.x, (float) dir.z));
        }
    }

    /** Local optimistic swing of {@code move} on a left click. / 本机左键的乐观挥刀。 */
    static void startOptimisticSwing(UUID self, int move) {
        syncWorld();
        long now = Util.getMeasuringTimeMs();
        SWINGS.put(self, new Swing(move, now));
        optimisticStartMillis = now;
        optimisticPending = true;
    }

    /** Local predicted guard on a right click. / 本机右键的预判格挡。 */
    static void startPredictedGuard() {
        syncWorld();
        long now = Util.getMeasuringTimeMs();
        // A repeat press while the guard is up keeps it up instead of lowering it to raise again.
        // 举着时再次按下保持举起，不会先放下再抬起。
        if (now >= predictedGuardUntilMillis) {
            predictedGuardUntilMillis = now + PREDICTED_GUARD_MILLIS;
        } else {
            predictedGuardUntilMillis = Math.max(predictedGuardUntilMillis,
                    now + PREDICTED_GUARD_MILLIS - PREDICTED_GUARD_RAISE_MILLIS);
        }
    }

    /** Predicted guard raise 0..1 of the local player, or -1 when none. / 本机预判格挡的抬起进度，没有时为 -1。 */
    public static float predictedGuardRaise() {
        syncWorld();
        long now = Util.getMeasuringTimeMs();
        if (now >= predictedGuardUntilMillis) {
            return -1.0F;
        }
        long elapsed = PREDICTED_GUARD_MILLIS - (predictedGuardUntilMillis - now);
        return Math.min(1.0F, Math.max(0.0F, elapsed / (float) PREDICTED_GUARD_RAISE_MILLIS));
    }

    /** Swing progress 0..1 of {@code actor}, or -1 when none runs. / 挥刀进度 0..1，没有时为 -1。 */
    public static float swingProgress(UUID actor) {
        syncWorld();
        Swing swing = SWINGS.get(actor);
        if (swing == null) {
            return -1.0F;
        }
        long elapsed = Util.getMeasuringTimeMs() - swing.startMillis();
        if (elapsed >= SWING_MILLIS || elapsed < 0L) {
            SWINGS.remove(actor);
            return -1.0F;
        }
        return elapsed / (float) SWING_MILLIS;
    }

    /** The move of {@code actor}'s current swing (sweep when none). / 当前挥刀的招式（没有时为横斩）。 */
    public static int swingMove(UUID actor) {
        Swing swing = SWINGS.get(actor);
        return swing == null ? RivalLongbladeMoves.MOVE_SWEEP : swing.move();
    }

    /** Roll progress 0..1 of {@code actor}, or -1 when none runs. / 翻滚进度 0..1，没有时为 -1。 */
    public static float rollProgress(UUID actor) {
        syncWorld();
        Roll roll = ROLLS.get(actor);
        if (roll == null) {
            return -1.0F;
        }
        long elapsed = Util.getMeasuringTimeMs() - roll.startMillis();
        if (elapsed >= ROLL_MILLIS || elapsed < 0L) {
            ROLLS.remove(actor);
            return -1.0F;
        }
        return elapsed / (float) ROLL_MILLIS;
    }

    /** Horizontal world direction of {@code actor}'s running roll, or null. / 正在进行的翻滚的水平世界方向。 */
    public static @Nullable Vec3d rollDirection(UUID actor) {
        Roll roll = ROLLS.get(actor);
        if (roll == null || Util.getMeasuringTimeMs() - roll.startMillis() >= ROLL_MILLIS) {
            return null;
        }
        return new Vec3d(roll.dirX(), 0.0, roll.dirZ());
    }

    /** Whether the local player is rolling. / 本机玩家是否正在翻滚。 */
    public static boolean localRolling() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && rollProgress(client.player.getUuid()) >= 0.0F;
    }

    /** Drops every clock. / 清空所有计时。 */
    public static void clear() {
        SWINGS.clear();
        ROLLS.clear();
        optimisticPending = false;
        optimisticStartMillis = Long.MIN_VALUE;
        predictedGuardUntilMillis = 0L;
    }

    private static boolean isLocal(UUID actor) {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && client.player.getUuid().equals(actor);
    }

    /** Clears on a world change or disconnect, seen as a new {@code client.world}. / 世界变化或断开时清空。 */
    private static void syncWorld() {
        ClientWorld current = MinecraftClient.getInstance().world;
        if (current != world.get()) {
            world = new WeakReference<>(current);
            clear();
        }
    }
}
