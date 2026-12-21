package dev.caecorthus.sparkdlc.role.civilian.seeker.device;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerDeviceKind;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerSessionMode;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.scan.DetectionDeviceItem;
import dev.caecorthus.sparkdlc.role.civilian.seeker.scan.SeekerScanRun;
import dev.caecorthus.sparkdlc.role.civilian.seeker.scan.SeekerScanService;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The Search Car ({@code sparkdlc:seeker_car}); movement delegates to {@code SeekerCarMovement} (WP-09): the server
 * tick calls {@code SeekerCarMovement.serverIdleTick(this)} every tick (WP-09 no-ops while driven),
 * {@code isLogicalSideForUpdatingMovement} returns {@code SeekerCarMovement.isLogicalSide(this)}, and while
 * {@code clientDriveHook().isLocallyDriven(this)} the client ignores tracker position/velocity updates because the
 * WP-10a driver positions the entity. Other clients interpolate tracker updates boat-style over three steps.
 * Interaction: owner outside a session → {@code SeekerDeviceService.recallCar}. Idle cars step off corpses and break
 * (VOID) when they fall below the play area; only driven cars emit the throttled motor sound.
 * 搜寻小车（{@code sparkdlc:seeker_car}）；移动逻辑委托给 {@code SeekerCarMovement}（WP-09）：服务端每刻调用
 * {@code serverIdleTick}（驾驶中由 WP-09 空操作），逻辑端判定委托 {@code isLogicalSide}；本地驾驶时客户端忽略追踪包的
 * 位置与速度，由 WP-10a 驾驶器定位实体；其他客户端按船式三步插值。交互：拥有者在会话外右键 →
 * {@code SeekerDeviceService.recallCar}。空闲小车会让开尸体，掉到游戏区域下方时按 VOID 损坏；只有被驾驶的小车
 * 才会发出节流的电机声。
 */
public class SeekerCarEntity extends SeekerDeviceEntity {
    private static final int INTERPOLATION_STEPS = 3;

    /** Squared displacement below which a driven move counts as standing still. / 视为静止的平方位移阈值。 */
    private static final double MOTOR_MIN_MOVE_SQUARED = 1.0E-4;

    /** Client-visible: a detection device is mounted, and whether it is scanning right now. / 客户端可见：是否装有探测装置，以及它此刻是否正在探测。 */
    private static final TrackedData<Boolean> HAS_SCANNER =
            DataTracker.registerData(SeekerCarEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> SCANNING =
            DataTracker.registerData(SeekerCarEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** The mounted device scans from just above the roof. / 车载装置从车顶稍上方探测。 */
    private static final double SCAN_HEIGHT = SeekerRules.CAR_HEIGHT + 0.1D;

    /** Server only. / 仅服务端。 */
    private @Nullable SeekerScanRun scanner;
    private int lastMotorSoundAge = Integer.MIN_VALUE / 2;
    @Nullable
    private Vec3d lastDrivenPosition;
    private int lerpTicks;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private float lerpYaw;

    public SeekerCarEntity(EntityType<? extends SeekerCarEntity> type, World world) {
        super(type, world);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(HAS_SCANNER, false);
        builder.add(SCANNING, false);
    }

    public boolean hasScanner() {
        return dataTracker.get(HAS_SCANNER);
    }

    public boolean isScanning() {
        return dataTracker.get(SCANNING);
    }

    /** Server: from now on the car carries this scan. / 服务端：从此由小车承载这次探测。 */
    public void mountScanner(SeekerScanRun scanner) {
        this.scanner = scanner;
        dataTracker.set(HAS_SCANNER, true);
    }

    /** Server only: who mounted the device it carries, or null. / 仅服务端：所载装置的安装者，没有则为 null。 */
    public @Nullable UUID scannerOwnerUuid() {
        return scanner == null ? null : scanner.ownerUuid();
    }

    private void tickScanner(ServerWorld world) {
        if (scanner != null && !scanner.tick(world, getPos().add(0.0D, SCAN_HEIGHT, 0.0D))) {
            scanner = null;
            dataTracker.set(HAS_SCANNER, false);
        }
        dataTracker.set(SCANNING, scanner != null && scanner.isScanning());
    }

    @Override
    public SeekerDeviceKind kind() {
        return SeekerDeviceKind.CAR;
    }

    @Override
    public double targetingMargin() {
        return SeekerRules.CAR_TARGET_MARGIN;
    }

    /**
     * Frozen hook: the server calls this each time it accepts a driven move; the entity throttles the motor sound
     * ({@link SeekerRules#MOTOR_SOUND_INTERVAL_TICKS}). Idle cars stay silent.
     * 冻结钩子：服务端每接受一次驾驶移动就调用一次；由实体按间隔节流电机声。静止的小车保持安静。
     */
    public void onDrivenMove() {
        if (getWorld().isClient() || isRemoved()) {
            return;
        }
        // A driven car that stands still (accepted zero-length moves) stays silent too (S2).
        // 被驾驶但静止不动的小车（被接受的零位移移动）同样保持安静（S2）。
        Vec3d position = getPos();
        boolean moved = lastDrivenPosition == null
                || lastDrivenPosition.squaredDistanceTo(position) > MOTOR_MIN_MOVE_SQUARED;
        lastDrivenPosition = position;
        if (moved && age - lastMotorSoundAge >= SeekerRules.MOTOR_SOUND_INTERVAL_TICKS) {
            lastMotorSoundAge = age;
            SeekerDeviceSounds.playMotor(this);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) {
            return;
        }
        if (getWorld().isClient()) {
            clientInterpolate();
            return;
        }
        SeekerCarMovement.serverIdleTick(this);
        if (isRemoved() || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        Box playArea = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        if (SeekerPlacementRules.isBelowPlayArea(getY(), playArea)) {
            // Fell out of the train: 90 s, never marks. Idempotent if WP-09's checks got there first.
            // 掉出列车：90 秒，不标记。若 WP-09 的检查已先处理则幂等。
            SeekerDeviceService.breakDevice(this, SeekerBreakSource.VOID, null);
            return;
        }
        tickScanner(world);
        if (age % SeekerPlacementRules.BODY_PUSH_INTERVAL_TICKS == 0 && !isDriven()) {
            pushOffBodies(world, playArea);
        }
    }

    /** Server: the owner is remote-controlling this car right now. / 服务端：拥有者此刻正在遥控这辆小车。 */
    private boolean isDriven() {
        ServerPlayerEntity owner = SeekerDeviceService.findOwner(this);
        if (owner == null) {
            return false;
        }
        SeekerStatusComponent status = SeekerStatusComponent.KEY.get(owner);
        return status.sessionMode() == SeekerSessionMode.CAR && status.carEntityId() == getId();
    }

    /** Keeps an idle car from covering a corpse (body bag, inspection). / 防止空闲小车挡住尸体（装袋、检查）。 */
    private void pushOffBodies(ServerWorld world, Box playArea) {
        List<PlayerBodyEntity> bodies = world.getEntitiesByClass(PlayerBodyEntity.class, getBoundingBox(),
                body -> body.isAlive() && !body.isRemoved());
        if (bodies.isEmpty()) {
            return;
        }
        Vec3d direction = SeekerPlacementRules.pushOffDirection(getPos(), bodies.getFirst().getPos(), getYaw());
        Vec3d target = getPos().add(direction.multiply(SeekerPlacementRules.BODY_PUSH_DISTANCE));
        if (SeekerPlacementRules.withinPlayArea(playArea, target)
                && world.isSpaceEmpty(this, SeekerPlacementRules.carClearanceBox(target))
                && !world.isSpaceEmpty(this, SeekerPlacementRules.carSupportProbe(target))) {
            setPosition(target);
        }
    }

    // ---- Interaction ----

    /**
     * Server: the owner outside a session recalls the car (vanilla reach already validated the interaction).
     * Before that, anybody who sneaks with a detection device in hand mounts it on the car.
     * Client: SUCCESS only for the local owner (read from the owner-only component), PASS for everyone else.
     * 在此之前，任何手持探测装置并潜行的人会把它装到车上。
     * 服务端：会话外的拥有者右键回收（原版已校验交互距离）。客户端：仅本地拥有者（读取仅拥有者组件）返回 SUCCESS，其他人 PASS。
     */
    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSneaking() && stack.getItem() instanceof DetectionDeviceItem) {
            return !(player instanceof ServerPlayerEntity holder) || SeekerScanService.mount(holder, this, stack)
                    ? ActionResult.SUCCESS : ActionResult.FAIL;
        }
        // Leave the click to a device in the other hand instead of recalling the car. / 把点击留给另一只手中的装置，而不是回收小车。
        if (player.isSneaking() && hand == Hand.MAIN_HAND
                && player.getOffHandStack().getItem() instanceof DetectionDeviceItem) {
            return ActionResult.PASS;
        }
        if (getWorld().isClient()) {
            SeekerStatusComponent status = SeekerStatusComponent.KEY.get(player);
            return status.carEntityId() == getId()
                    && status.sessionMode() == SeekerSessionMode.NONE ? ActionResult.SUCCESS : ActionResult.PASS;
        }
        if (player instanceof ServerPlayerEntity owner && isOwnedBy(owner.getUuid())) {
            return SeekerDeviceService.recallCar(owner, this);
        }
        return ActionResult.PASS;
    }

    // ---- Movement delegation (WP-09) and client interpolation ----

    @Override
    public boolean isLogicalSideForUpdatingMovement() {
        return SeekerCarMovement.isLogicalSide(this);
    }

    /**
     * Client only: true while the local WP-10a driver positions this car. The hook is consulted only on the client,
     * because an integrated server shares the JVM (and entity ids) with the client that installed it.
     * 仅客户端：本地 WP-10a 驾驶器正在定位这辆小车时为 true。只在客户端查询钩子，因为集成服务端与安装钩子的客户端
     * 共享同一 JVM（以及实体 id）。
     */
    private boolean isLocallyDriven() {
        if (!getWorld().isClient()) {
            return false;
        }
        SeekerCarMovement.ClientDriveHook hook = SeekerCarMovement.clientDriveHook();
        return hook != null && hook.isLocallyDriven(this);
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch,
                                               int interpolationSteps) {
        if (isLocallyDriven()) {
            lerpTicks = 0;
            return;
        }
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYaw = yaw;
        lerpTicks = INTERPOLATION_STEPS;
    }

    @Override
    public void setVelocityClient(double x, double y, double z) {
        if (!isLocallyDriven()) {
            super.setVelocityClient(x, y, z);
        }
    }

    private void clientInterpolate() {
        if (isLocallyDriven()) {
            lerpTicks = 0;
            return;
        }
        if (lerpTicks > 0) {
            lerpPosAndRotation(lerpTicks, lerpX, lerpY, lerpZ, lerpYaw, getPitch());
            lerpTicks--;
        }
    }

    @Override
    public double getLerpTargetX() {
        return lerpTicks > 0 ? lerpX : getX();
    }

    @Override
    public double getLerpTargetY() {
        return lerpTicks > 0 ? lerpY : getY();
    }

    @Override
    public double getLerpTargetZ() {
        return lerpTicks > 0 ? lerpZ : getZ();
    }

    @Override
    public float getLerpTargetYaw() {
        return lerpTicks > 0 ? lerpYaw : getYaw();
    }
}
