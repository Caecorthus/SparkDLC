/*
 * Derived from StarRailExpress PriestHeavenManager, PriestRoleData and PriestSpeedMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import org.jetbrains.annotations.Nullable;

/**
 * How a living Priest moves, on both sides ("转变后可穿透门与方块，无碰撞体积；奔跑会持续加速，最高提升至500%的移速"). Every
 * seam asks {@link #isMobile}: the block-shape mixin, the speed mixin, the entity-collision exemption, the suffocation
 * exemption and {@link PriestComponent}'s ramp. The client half calls the same methods, so the owning client predicts
 * exactly what the server accepts.
 *
 * <p><b>Who.</b> A player whose REAL role ({@code GameWorldComponent#getRole}, synced to every client, never
 * {@code isRole}: a Black Raven or Coroner disguise grants nothing) is the Priest, in a running round, not on Wathe's
 * dead list and not a spectator. It starts with the conversion and ends with the Priest's death, a role change or the
 * round; nothing else needs to be synced for it.</p>
 *
 * <p><b>Blocks.</b> StarRailExpress only empties door shapes for the Priest; the owner's text says doors and blocks.
 * Here every block is passable except what the Priest can stand on or step onto: of a block's collision boxes, the
 * ones whose top is no higher than the Priest's feet plus {@link #STEP_REACH} stay, the rest vanish
 * ({@link #passableShape}). So the floor under the feet is always solid (the Priest cannot fall through the map),
 * walls, doors, windows and ceilings are air, a slab or a carpet is stepped onto as usual, and a staircase is climbed
 * one half-step at a time (its lower half stays, and from there its upper half does). A full block one step up from a
 * slab the Priest stands on is a step too. Boxes are kept or dropped whole, never cut, so a wall never turns into a
 * ledge to climb. Rays ({@code RaycastShapeScope}) keep the real shapes: sight, aim and interaction are unchanged.</p>
 *
 * <p><b>Speed.</b> A ramp of {@link #SPEED_RAMP_TICKS} ticks: +1 per moving tick, -2 per idle tick. The multiplier on
 * the player's final movement speed is {@code 1 + (MAX_SPEED_MULTIPLIER - 1) * ramp}, 5 at full ramp (the owner's
 * 500 %; StarRailExpress's code has 10). While auto-running the ramp never reads below {@link #AUTO_RUN_RAMP_FLOOR}.</p>
 *
 * 存活神父在两端的移动方式（“转变后可穿透门与方块，无碰撞体积；奔跑会持续加速，最高提升至500%的移速”）。每个接缝都询问
 * {@link #isMobile}：方块形状 mixin、移速 mixin、实体碰撞豁免、窒息豁免以及 {@link PriestComponent} 的加速累计。客户端部分调用
 * 同样的方法，因此本人客户端的预测与服务端接受的完全一致。
 *
 * <p><b>对象。</b>真实职业（{@code GameWorldComponent#getRole}，同步给每个客户端，从不使用 {@code isRole}：黑羽鸦或验尸官的伪装
 * 不会获得任何效果）为神父的玩家，对局进行中、不在 Wathe 死亡名单上、且不是旁观者。它随转变开始，随神父死亡、身份变化或对局结束
 * 而结束；不需要为它同步任何额外状态。</p>
 *
 * <p><b>方块。</b>StarRailExpress 只为神父清空门的形状；所有者的文案写的是门与方块。这里除了神父能站上或迈上的部分，所有方块都
 * 可穿过：方块的各个碰撞箱中，顶面不高于神父脚底加 {@link #STEP_REACH} 的保留，其余消失（{@link #passableShape}）。因此脚下的
 * 地板永远是实心的（神父不会掉出地图），墙、门、窗与天花板都是空气，台阶砖或地毯照常迈上去，楼梯每次迈半级（先保留下半级，站上
 * 去后上半级也保留）。站在台阶砖上时，高一级的整块方块同样是一级台阶。碰撞箱只会整个保留或整个去掉，从不切割，因此墙不会变成
 * 可以攀爬的台沿。射线（{@code RaycastShapeScope}）仍使用真实形状：视线、瞄准与交互不变。</p>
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
    /** A player's vanilla step height: what is this far above the feet, or lower, stays solid. / 玩家的原版跨步高度。 */
    public static final double STEP_REACH = 0.6D;
    private static final double SHAPE_EPSILON = 1.0E-5D;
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

    // ---- Blocks / 方块 ----

    /**
     * Server thread only: the player whose accepted move vanilla is checking right now, and the feet height that move
     * started from ({@link #beginMoveValidation}). Read on both threads, but only the server thread ever holds this
     * very player object, so a client thread never matches it.
     * 仅服务端线程：原版此刻正在校验其移动的玩家，以及该次移动开始时的脚底高度（{@link #beginMoveValidation}）。两个线程都会读取，
     * 但只有服务端线程持有这个玩家对象，客户端线程永远不会与之相等。
     */
    private static volatile @Nullable PlayerEntity validatedPlayer;
    private static volatile double validatedFeetY;

    /**
     * The feet height the Priest's passable shapes are decided by: the player's own, except during vanilla's check of
     * a move packet the server already applied ({@code ServerPlayNetworkHandler#isPlayerNotCollidingWithBlocks}).
     * That check asks for the shapes after the player was moved, while the client and the server's own
     * {@code move} decided them at the height the move started from; a move that rises (a jump, a step onto a slab or
     * a stair) would turn a wall it entered solid in between, and the server would send the Priest back. For the
     * length of that check the height is the one the move started from.
     * 决定神父可穿过形状的脚底高度：通常是玩家自身的高度；但在原版校验一个服务端已应用的移动包时
     * （{@code ServerPlayNetworkHandler#isPlayerNotCollidingWithBlocks}）例外。该校验在玩家已被移动之后查询形状，而客户端与
     * 服务端自己的 {@code move} 是按移动开始时的高度判定的；上升的移动（跳跃、迈上台阶砖或楼梯）会让途中进入的墙在两者之间变成
     * 实心，服务端就会把神父拉回去。在该校验期间，高度取移动开始时的那个。
     */
    public static double feetY(PlayerEntity player) {
        return player == validatedPlayer ? validatedFeetY : player.getY();
    }

    /** Server thread: vanilla starts checking a move of {@code player} that began at {@code feetBeforeMove}. / 开始校验。 */
    public static void beginMoveValidation(PlayerEntity player, double feetBeforeMove) {
        validatedFeetY = feetBeforeMove;
        validatedPlayer = player;
    }

    /** Server thread: the check is over. / 校验结束。 */
    public static void endMoveValidation() {
        validatedPlayer = null;
    }

    /**
     * The part of a block's collision shape a Priest whose feet are at {@code feetY} still collides with; see the class
     * comment, "Blocks". {@code shape} is in block-local coordinates, {@code blockY} the block's Y.
     * 脚底位于 {@code feetY} 的神父仍会与之碰撞的那部分方块碰撞形状；见类注释“方块”。{@code shape} 为方块局部坐标，
     * {@code blockY} 为方块的 Y。
     */
    public static VoxelShape passableShape(VoxelShape shape, int blockY, double feetY) {
        if (shape.isEmpty()) {
            return shape;
        }
        double limit = feetY + STEP_REACH - blockY + SHAPE_EPSILON;
        if (shape.getMax(Direction.Axis.Y) <= limit) {
            return shape;
        }
        if (shape.getMin(Direction.Axis.Y) >= limit) {
            return VoxelShapes.empty();
        }
        VoxelShape[] kept = {VoxelShapes.empty()};
        shape.forEachBox((minX, minY, minZ, maxX, maxY, maxZ) -> {
            if (maxY <= limit) {
                kept[0] = VoxelShapes.union(kept[0], VoxelShapes.cuboid(minX, minY, minZ, maxX, maxY, maxZ));
            }
        });
        return kept[0];
    }
}
