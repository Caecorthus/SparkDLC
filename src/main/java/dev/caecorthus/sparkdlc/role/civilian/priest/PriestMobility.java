/*
 * Derived from StarRailExpress PriestHeavenManager, PriestRoleData and PriestSpeedMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Door passing and the speed ramp share {@link #isMobile} on the client and server.
 *
 * <p><b>Who.</b> A player whose REAL role ({@code GameWorldComponent#getRole}, synced to every client, never
 * {@code isRole}: a Black Raven or Coroner disguise grants nothing) is the Priest, in a running round, not on Wathe's
 * dead list and not a spectator. It starts with the conversion and ends with the Priest's death, a role change or the
 * round; nothing else needs to be synced for it.</p>
 *
 * <p><b>Speed.</b> A ramp of {@link #SPEED_RAMP_TICKS} ticks: +1 per moving tick, -2 per idle tick. The multiplier on
 * the player's final movement speed is {@code 1 + (MAX_SPEED_MULTIPLIER - 1) * ramp}, 5 at full ramp (the owner's
 * 500 %; StarRailExpress's code has 10). While auto-running the ramp never reads below {@link #AUTO_RUN_RAMP_FLOOR}.</p>
 *
 * 双端的穿门和加速累计共用 {@link #isMobile} 判定。
 *
 * <p><b>对象。</b>真实职业（{@code GameWorldComponent#getRole}，同步给每个客户端，从不使用 {@code isRole}：黑羽鸦或验尸官的伪装
 * 不会获得任何效果）为神父的玩家，对局进行中、不在 Wathe 死亡名单上、且不是旁观者。它随转变开始，随神父死亡、身份变化或对局结束
 * 而结束；不需要为它同步任何额外状态。</p>
 *
 * <p><b>速度。</b>{@link #SPEED_RAMP_TICKS} tick 的累计：移动的每 tick +1，静止的每 tick -2。玩家最终移速的倍率为
 * {@code 1 + (MAX_SPEED_MULTIPLIER - 1) * ramp}，累计满时为 5（所有者的 500%；StarRailExpress 代码中为 10）。自动奔跑时累计
 * 读数不低于 {@link #AUTO_RUN_RAMP_FLOOR}。</p>
 */
public final class PriestMobility {
    /** 4 s of moving to full speed. / 移动 4 秒达到最高速度。 */
    public static final int SPEED_RAMP_TICKS = 4 * 20;
    /** The multiplier at full ramp: 500 %. / 累计满时的倍率：500%。 */
    public static final float MAX_SPEED_MULTIPLIER = 5.0F;
    /** StarRailExpress {@code PriestSpeedMixin}: the ramp's floor while auto-running. / 自动奔跑时累计读数的下限。 */
    public static final float AUTO_RUN_RAMP_FLOOR = 0.25F;
    public static final int RAMP_GAIN_PER_MOVING_TICK = 1;
    public static final int RAMP_LOSS_PER_IDLE_TICK = 2;
    /** Thresholds of "moving" (StarRailExpress {@code isMovingForSpeedRamp}). / “正在移动”的阈值。 */
    private static final float INPUT_EPSILON = 1.0E-4F;
    private static final double HORIZONTAL_SPEED_SQUARED_EPSILON = 1.0E-5D;

    private PriestMobility() {
    }

    /** See the class comment, "Who". / 见类注释“对象”。 */
    public static boolean isMobile(@Nullable PlayerEntity player) {
        if (player == null || player.isSpectator()) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.isRunning()
                && PriestRules.isPriest(game.getRole(player))
                && !game.isPlayerDead(player.getUuid());
    }

    // ---- Speed / 速度 ----

    /** The ramp as a fraction 0..1, with the auto-run floor. / 累计占比 0..1，含自动奔跑下限。 */
    public static float rampFraction(int sprintTicks, boolean autoSprint) {
        float ramp = Math.clamp(sprintTicks / (float) SPEED_RAMP_TICKS, 0.0F, 1.0F);
        return autoSprint ? Math.max(ramp, AUTO_RUN_RAMP_FLOOR) : ramp;
    }

    /** The multiplier for a ramp state: 1 at rest, {@link #MAX_SPEED_MULTIPLIER} at full ramp. / 某一累计状态下的倍率。 */
    public static float speedMultiplier(int sprintTicks, boolean autoSprint) {
        return 1.0F + (MAX_SPEED_MULTIPLIER - 1.0F) * rampFraction(sprintTicks, autoSprint);
    }

    /**
     * The multiplier on this player's final movement speed right now: 1 for anyone who is not a mobile Priest. Reads
     * the side's own {@link PriestComponent} (the owning client predicts its ramp, the server keeps its own).
     * 该玩家此刻最终移速的倍率：不是可行动神父的任何人都为 1。读取本端自己的 {@link PriestComponent}（本人客户端预测自己的累计，
     * 服务端维护自己的一份）。
     */
    public static float speedMultiplier(@Nullable PlayerEntity player) {
        if (!isMobile(player)) {
            return 1.0F;
        }
        PriestComponent state = PriestComponent.KEY.get(player);
        return speedMultiplier(state.sprintTicks(), state.autoSprint());
    }

    /** The ramp after one more tick. / 再过一 tick 后的累计。 */
    public static int nextSprintTicks(int sprintTicks, boolean moving) {
        return moving
                ? Math.min(SPEED_RAMP_TICKS, sprintTicks + RAMP_GAIN_PER_MOVING_TICK)
                : Math.max(0, sprintTicks - RAMP_LOSS_PER_IDLE_TICK);
    }

    /**
     * StarRailExpress's "moving" for the ramp, from what one side knows of the player without the position: sprinting,
     * a movement input, or a horizontal velocity. On the owning client that is the real input; the server, which gets
     * no input and no velocity from a walking player, adds the position change ({@link PriestComponent}).
     * StarRailExpress 用于累计的“正在移动”，取自一端无需位置即可得知的信息：疾跑、移动输入或水平速度。在本人客户端这就是真实
     * 输入；服务端收不到行走玩家的输入与速度，因此另外加上位置变化（{@link PriestComponent}）。
     */
    public static boolean showsMovement(PlayerEntity player) {
        return player.isSprinting()
                || Math.abs(player.sidewaysSpeed) > INPUT_EPSILON
                || Math.abs(player.forwardSpeed) > INPUT_EPSILON
                || player.getVelocity().horizontalLengthSquared() > HORIZONTAL_SPEED_SQUARED_EPSILON;
    }
}
