package dev.caecorthus.sparkdlc.item.noose;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerDeviceKind;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The placed Noose: the knot under a block, with the rope and its loop drawn below it. It is a Seeker device
 * ({@link SeekerDeviceKind#NOOSE}) only to share the Seeker's break pipeline (owner spec 2026-12-04: it breaks exactly
 * like the Seeker's car); every Seeker-specific path hands it straight to {@link NooseService}. A caught victim RIDES
 * the noose: the vehicle keeps it still in the air on both sides without a per-tick teleport, and vanilla's floating
 * kick ignores a passenger. {@link #updatePassengerPosition} places the victim under the knot, lifted over
 * {@link NooseRules#LIFT_TICKS}. Tracked data carries only what clients draw: the strangle clock, the lift start, the
 * rescuer and the rescue progress. Owner and match id stay server-only in the base class. Never saved.
 * 放置后的套绳：方块下方的绳结，绳子与绳圈画在它下面。它是搜寻者设备（{@link SeekerDeviceKind#NOOSE}）只是为了共用搜寻者的损坏
 * 管线（所有者规格 2026-12-04：与搜寻者小车的破坏机制相同）；每条搜寻者专用路径都直接交给 {@link NooseService}。被套住的受害者
 * 骑乘在套绳上：载具在两端都能把它固定在半空，无需每 tick 传送，原版的悬空踢出也不检查乘客。{@link #updatePassengerPosition}
 * 把受害者放在绳结下方，并在 {@link NooseRules#LIFT_TICKS} 内提起。追踪数据只携带客户端绘制所需的内容：勒杀计时、提起开始时刻、
 * 解救者与解救进度。拥有者与对局 id 仍只存在于基类的服务端字段中。从不存盘。
 */
public class NooseEntity extends SeekerDeviceEntity {
    /** Strangle ticks elapsed (stands still during a rescue). / 已经过的勒杀 tick（解救期间不走）。 */
    private static final TrackedData<Integer> HANG_TICKS =
            DataTracker.registerData(NooseEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** Entity age when the victim was caught, or -1. / 套住受害者时的实体年龄，未套住为 -1。 */
    private static final TrackedData<Integer> LIFT_START_AGE =
            DataTracker.registerData(NooseEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** The victim's feet height when it was caught. / 被套住时受害者的脚底高度。 */
    private static final TrackedData<Float> LIFT_FROM_Y =
            DataTracker.registerData(NooseEntity.class, TrackedDataHandlerRegistry.FLOAT);
    /** Network id of the player rescuing, or -1. / 正在解救的玩家的网络 id，没有为 -1。 */
    private static final TrackedData<Integer> RESCUER_ID =
            DataTracker.registerData(NooseEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** Rescue ticks accumulated by the current rescuer. / 当前解救者已累计的解救 tick。 */
    private static final TrackedData<Integer> RESCUE_TICKS =
            DataTracker.registerData(NooseEntity.class, TrackedDataHandlerRegistry.INTEGER);

    /** Server only: world time of the current rescuer's last press. / 仅服务端：当前解救者最后一次按压的世界时间。 */
    private long lastRescuePress;

    public NooseEntity(EntityType<? extends NooseEntity> type, World world) {
        super(type, world);
    }

    @Override
    public SeekerDeviceKind kind() {
        return SeekerDeviceKind.NOOSE;
    }

    @Override
    public double targetingMargin() {
        return NooseRules.TARGETING_MARGIN;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(HANG_TICKS, 0);
        builder.add(LIFT_START_AGE, -1);
        builder.add(LIFT_FROM_Y, 0.0F);
        builder.add(RESCUER_ID, -1);
        builder.add(RESCUE_TICKS, 0);
    }

    // ---- Lifecycle: the noose's own rules replace the Seeker's owner-of-record check ----

    /**
     * The Seeker self-check asks for a Seeker owner of record; a noose answers to {@link NooseService} instead.
     * 搜寻者自检要求搜寻者拥有者记录；套绳改由 {@link NooseService} 判定。
     */
    @Override
    protected boolean passesServerSelfCheck(ServerWorld world) {
        return NooseService.passesSelfCheck(world, this);
    }

    @Override
    public void tick() {
        super.tick();
        if (!isRemoved() && getWorld() instanceof ServerWorld world) {
            NooseService.tick(world, this);
        }
    }

    /** Every way a noose leaves the world frees its victim first. / 套绳以任何方式离开世界前都先放下受害者。 */
    @Override
    public void remove(RemovalReason reason) {
        if (getWorld() instanceof ServerWorld world) {
            NooseService.onRemoved(world, this);
        }
        super.remove(reason);
    }

    /**
     * An occupied knot takes no hits: the victim's head hangs right under it, so a shot or stab at the victim would
     * otherwise strike the knot first and free the victim. While someone hangs, the rescue (or the clock) decides.
     * 有人被吊着时绳结不可被命中：受害者的头就在绳结正下方，否则瞄准受害者的射击或刺击会先打中绳结并把人放下。有人被吊着时，由解救
     * （或计时）决定结果。
     */
    @Override
    public boolean canHit() {
        return super.canHit() && !isOccupied();
    }

    // ---- Riding: the victim hangs under the knot ----

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof PlayerEntity && !hasPassengers();
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater positionUpdater) {
        if (!hasPassenger(passenger)) {
            return;
        }
        positionUpdater.accept(passenger, getX(), victimFeetY(1.0F), getZ());
    }

    /**
     * Where a released victim lands: straight under the knot at the feet height it was caught at (it stood there, so
     * the spot is free), never vanilla's default of the vehicle's top face, which is inside the block above. Every
     * release dismounts while the noose is still alive ({@code NooseService} calls it before {@code super.remove}), so
     * vanilla asks this method rather than falling back to the vehicle's own height.
     * 被放下的受害者落在哪里：绳结正下方、被套住时的脚底高度（它原本就站在那里，因此该处无遮挡），而不是原版默认的载具顶面——那里在
     * 上方方块之内。每次放下都在套绳仍存活时下车（{@code NooseService} 在 {@code super.remove} 之前调用），因此原版会询问本方法，而不会
     * 退回载具自身的高度。
     */
    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        if (!isOccupied()) {
            return super.updatePassengerForDismount(passenger);
        }
        return new Vec3d(getX(), liftFromY(), getZ());
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < NooseRules.RENDER_DISTANCE_SQUARED;
    }

    /**
     * Frustum culling box: the knot plus the rope and loop below it, down to the deepest a victim can hang.
     * 视锥剔除用的包围盒：绳结加上其下方的绳子与绳圈，一直到受害者可能被吊到的最低处。
     */
    @Override
    public Box getVisibilityBoundingBox() {
        return getBoundingBox().stretch(0.0D, -NooseRules.TRIGGER_DEPTH, 0.0D).expand(NooseRules.LOOP_RADIUS, 0.0D,
                NooseRules.LOOP_RADIUS);
    }

    // ---- Read by both sides (renderer, HUD, screen effect) ----

    /** Height of the block's underside the rope hangs from. / 绳子所挂方块底面的高度。 */
    public double ropeTopY() {
        return getY() + NooseRules.BOX_SIZE;
    }

    /** The hanged player, if any. / 被吊着的玩家（如有）。 */
    @Nullable
    public PlayerEntity victim() {
        return getFirstPassenger() instanceof PlayerEntity player ? player : null;
    }

    public boolean isOccupied() {
        return dataTracker.get(LIFT_START_AGE) >= 0;
    }

    public int hangTicks() {
        return dataTracker.get(HANG_TICKS);
    }

    public int rescuerId() {
        return dataTracker.get(RESCUER_ID);
    }

    public int rescueTicks() {
        return dataTracker.get(RESCUE_TICKS);
    }

    /** Fractional ticks since the catch, for the lift (0 before one). / 自套住起的小数 tick，用于提起（未套住为 0）。 */
    public double liftTicks(float tickDelta) {
        int start = dataTracker.get(LIFT_START_AGE);
        return start < 0 ? 0.0D : Math.max(0.0D, age - start + tickDelta - 1.0F);
    }

    /** The victim's feet height when it was caught. / 被套住时受害者的脚底高度。 */
    public double liftFromY() {
        return dataTracker.get(LIFT_FROM_Y);
    }

    /** Feet height of the victim at {@code tickDelta}. / 在 {@code tickDelta} 时受害者的脚底高度。 */
    public double victimFeetY(float tickDelta) {
        return NooseRules.victimFeetY(dataTracker.get(LIFT_FROM_Y), ropeTopY(), liftTicks(tickDelta));
    }

    // ---- Server-side mutators, used by NooseService only ----

    void startHang(double victimFeetY) {
        dataTracker.set(LIFT_FROM_Y, (float) victimFeetY);
        dataTracker.set(LIFT_START_AGE, age);
        dataTracker.set(HANG_TICKS, 0);
    }

    void setHangTicks(int ticks) {
        dataTracker.set(HANG_TICKS, ticks);
    }

    void setRescue(int rescuerId, int ticks, long lastPress) {
        dataTracker.set(RESCUER_ID, rescuerId);
        dataTracker.set(RESCUE_TICKS, ticks);
        this.lastRescuePress = lastPress;
    }

    void clearRescue() {
        setRescue(-1, 0, 0L);
    }

    long lastRescuePress() {
        return lastRescuePress;
    }
}
