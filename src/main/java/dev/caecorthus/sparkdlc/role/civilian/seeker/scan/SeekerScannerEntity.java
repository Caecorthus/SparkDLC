package dev.caecorthus.sparkdlc.role.civilian.seeker.scan;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerDeviceKind;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerPlacementRules;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * A scanning gadget in the world (owner 2026-12-16): the placed recon scanner, and the detection device in flight and
 * stuck to a block. It sits on a block face ({@link #facing()}) and drives its own {@link SeekerScanRun}; a thrown one
 * flies on the server until it meets a block and starts working there. A device mounted on the Search Car is no entity:
 * the car carries the run itself.
 *
 * <p>It breaks like the Seeker's car, as a guest device ({@link SeekerDeviceEntity}, class comment): it has no place in
 * the Seeker's state machine, but a breaker is marked and suspected as for the car and the cameras
 * ({@link SeekerScanService#onBroken}).</p>
 *
 * 世界中的探测道具（所有者 2026-12-16）：放置好的侦查器，以及飞行中和吸附在方块上的探测装置。它贴在方块的一个面上
 * （{@link #facing()}）并驱动自己的 {@link SeekerScanRun}；投出的装置在服务端飞行，碰到方块后就地开始工作。装在搜寻小车上的
 * 探测装置不是实体：由小车自己承载探测。
 *
 * <p>它作为访客设备（见 {@link SeekerDeviceEntity} 类注释）与搜寻小车以同样方式被打坏：不进入搜寻者状态机，但打坏它的人与打坏
 * 小车、摄像头时一样会被标记并列为嫌疑人（{@link SeekerScanService#onBroken}）。</p>
 */
public final class SeekerScannerEntity extends SeekerDeviceEntity {
    /** Ray weapons' aiming margin around the small box. / 射线武器在小箱体外的瞄准余量。 */
    private static final double TARGET_MARGIN = 0.1D;
    /** Blocks per tick of a throw, and the fall and drag of vanilla's thrown items. / 投掷初速（格/刻），以及原版投掷物的下坠与阻力。 */
    private static final double THROW_SPEED = 1.2D;
    private static final double GRAVITY = 0.03D;
    private static final double DRAG = 0.99D;

    private static final TrackedData<Direction> FACING =
            DataTracker.registerData(SeekerScannerEntity.class, TrackedDataHandlerRegistry.FACING);
    private static final TrackedData<Boolean> SCANNING =
            DataTracker.registerData(SeekerScannerEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Optional<UUID>> PLACER =
            DataTracker.registerData(SeekerScannerEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

    private final SeekerScanner scanner;
    /** Server only: the velocity of a thrown device; null once it sits on a block. / 仅服务端：投出装置的速度；贴上方块后为 null。 */
    private @Nullable Vec3d flight;
    private @Nullable SeekerScanRun run;
    /** Client only: the last server position, applied on the tick so that it is drawn smoothly. / 仅客户端：最近的服务端位置，在刻内应用以平滑绘制。 */
    private @Nullable Vec3d trackedPosition;

    private SeekerScannerEntity(EntityType<? extends SeekerScannerEntity> type, World world, SeekerScanner scanner) {
        super(type, world);
        this.scanner = scanner;
        setNoGravity(true);
    }

    public static SeekerScannerEntity recon(EntityType<? extends SeekerScannerEntity> type, World world) {
        return new SeekerScannerEntity(type, world, SeekerScanner.RECON);
    }

    public static SeekerScannerEntity detector(EntityType<? extends SeekerScannerEntity> type, World world) {
        return new SeekerScannerEntity(type, world, SeekerScanner.DETECTOR);
    }

    /** Server: a recon scanner set on {@code side} at {@code hit}. / 服务端：放在 {@code side} 面 {@code hit} 处的侦查器。 */
    static SeekerScannerEntity placed(ServerWorld world, ServerPlayerEntity placer, Vec3d hit, Direction side) {
        SeekerScannerEntity entity = recon(SparkDlcEntities.reconScanner(), world);
        entity.setOwner(placer.getUuid(), SeekerTargeting.currentMatchId(world));
        entity.attach(hit, side);
        return entity;
    }

    /** Server: a detection device leaving the thrower's hand. / 服务端：离手的探测装置。 */
    static SeekerScannerEntity thrown(ServerWorld world, ServerPlayerEntity thrower) {
        SeekerScannerEntity entity = detector(SparkDlcEntities.detectionDevice(), world);
        entity.setOwner(thrower.getUuid(), SeekerTargeting.currentMatchId(world));
        entity.setCentre(thrower.getEyePos());
        entity.flight = thrower.getRotationVec(1.0F).multiply(THROW_SPEED);
        return entity;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(FACING, Direction.UP);
        builder.add(SCANNING, false);
        builder.add(PLACER, Optional.empty());
    }

    public SeekerScanner scanner() {
        return scanner;
    }

    /** The normal of the face it sits on (client-visible). / 所贴方块面的法线（客户端可见）。 */
    public Direction facing() {
        return dataTracker.get(FACING);
    }

    /** A scan is going on (client-visible: the light). / 正在探测（客户端可见：指示灯）。 */
    public boolean isScanning() {
        return dataTracker.get(SCANNING);
    }

    private Vec3d centre() {
        return getPos().add(0.0D, scanner.size() / 2.0D, 0.0D);
    }

    private void setCentre(Vec3d centre) {
        setPosition(centre.x, centre.y - scanner.size() / 2.0D, centre.z);
    }

    /** Sits on {@code side} at {@code hit}, its box outside the block, and starts working. / 贴在 {@code side} 面上（箱体位于方块之外）并开始工作。 */
    private void attach(Vec3d hit, Direction side) {
        setCentre(hit.add(Vec3d.of(side.getVector()).multiply(scanner.size() / 2.0D)));
        dataTracker.set(FACING, side);
        flight = null;
        run = new SeekerScanRun(scanner, ownerUuid());
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) {
            return;
        }
        if (!(getWorld() instanceof ServerWorld world)) {
            if (trackedPosition != null) {
                setPosition(trackedPosition);
                trackedPosition = null;
            }
            return;
        }
        if (flight != null) {
            fly(world, flight);
        } else if (run == null || !run.tick(world, centre())) {
            discard();
            return;
        }
        dataTracker.set(SCANNING, run != null && run.isScanning());
    }

    private void fly(ServerWorld world, Vec3d velocity) {
        Vec3d from = centre();
        Vec3d to = from.add(velocity);
        BlockHitResult hit = flightHit(world, from, to);
        if (hit.getType() == HitResult.Type.BLOCK) {
            attach(hit.getPos(), hit.getSide());
            world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_METAL_PLACE, SoundCategory.NEUTRAL,
                    0.7F, 1.5F);
            return;
        }
        setCentre(to);
        flight = velocity.multiply(DRAG).subtract(0.0D, GRAVITY, 0.0D);
        if (SeekerPlacementRules.isBelowPlayArea(getY(), MapVariablesWorldComponent.KEY.get(world).getPlayArea())) {
            discard();
        }
    }

    private BlockHitResult flightHit(ServerWorld world, Vec3d from, Vec3d to) {
        RaycastContext ray = new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, this);
        BlockHitResult hit = world.raycast(ray);
        if (!hit.isInsideBlock()) {
            return hit;
        }
        // VoxelShape samples 0.1% ahead and reports the opposite of travel if already inside. Trace the boxes
        // across that sample, including a face exactly at the tick boundary.
        // VoxelShape 在前方 0.1% 处采样，若已在内部就返回飞行反方向。跨过起点对碰撞箱求交，含恰好在刻边界碰到的面。
        BlockPos pos = hit.getBlockPos();
        VoxelShape shape = ray.getBlockShape(world.getBlockState(pos), world, pos);
        Vec3d before = from.lerp(hit.getPos(), -1.0D);
        BlockHitResult face = Box.raycast(shape.getBoundingBoxes(), before, hit.getPos(), pos);
        return face != null ? face : hit;
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int steps) {
        trackedPosition = new Vec3d(x, y, z);
    }

    // ---- Guest Seeker device / 搜寻者访客设备 ----

    @Override
    public boolean isGuestDevice() {
        return true;
    }

    @Override
    public SeekerDeviceKind kind() {
        return scanner == SeekerScanner.RECON ? SeekerDeviceKind.RECON_SCANNER : SeekerDeviceKind.DETECTION_DEVICE;
    }

    @Override
    public double targetingMargin() {
        return TARGET_MARGIN;
    }

    /** Also syncs the placer, so that their own weapons pass it by. / 同时同步放置者，使其自己的武器越过它。 */
    @Override
    public void setOwner(UUID ownerUuid, @Nullable String matchId) {
        super.setOwner(ownerUuid, matchId);
        dataTracker.set(PLACER, Optional.ofNullable(ownerUuid));
    }

    @Override
    public @Nullable UUID guestPlacerUuid() {
        return dataTracker.get(PLACER).orElse(null);
    }

    /** Works only while the player who set it does. / 只在放置它的玩家仍在局中时工作。 */
    @Override
    protected boolean passesServerSelfCheck(ServerWorld world) {
        return SeekerScanRun.workingOwner(world, ownerUuid()) != null;
    }

    @Override
    public void breakAsGuest(SeekerBreakSource source, @Nullable ServerPlayerEntity breaker) {
        SeekerScanService.onBroken(this, source, breaker);
    }
}
