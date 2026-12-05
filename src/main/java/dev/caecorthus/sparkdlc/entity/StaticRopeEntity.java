package dev.caecorthus.sparkdlc.entity;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import dev.doctor4t.wathe.index.WatheBlocks;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * The static rope (包芯静力绳) of a used deployer. FLYING while a thrown deployer is in the air; DEPLOYED once its steel
 * core is in a block: the entity then sits at the rope top (the core's end), {@link #getAnchor()} is where the core
 * went in, and the rope hangs straight down {@link #getRopeLength()} blocks. A deployed rope lasts
 * {@link StaticRopeRules#LIFETIME_TICKS} and then breaks with the item-break effect. A plain {@code Entity}, never a
 * {@code ProjectileEntity}, so projectile hooks never see it; it cannot be hit, pushed or saved, and it collides with
 * nothing: climbing is the power ascender's job ({@code StaticRopeService}).
 * 已使用的放置器产生的包芯静力绳。投出的放置器在空中时为 FLYING；钢芯插进方块后为 DEPLOYED：此时实体位于绳顶（钢芯末端），
 * {@link #getAnchor()} 是钢芯插入处，绳索从绳顶垂直下垂 {@link #getRopeLength()} 格。放置后持续
 * {@link StaticRopeRules#LIFETIME_TICKS}，随后以物品损坏特效消失。普通 {@code Entity} 而非 {@code ProjectileEntity}，只针对投射物
 * 的钩子不会处理它；它不可被击中、推动或保存，也不与任何东西碰撞：攀爬由动力爬绳器负责（{@code StaticRopeService}）。
 */
public final class StaticRopeEntity extends Entity {
    public enum State {
        FLYING,
        DEPLOYED
    }

    private static final TrackedData<Byte> STATE =
            DataTracker.registerData(StaticRopeEntity.class, TrackedDataHandlerRegistry.BYTE);
    /** Anchor minus position (the rope top) once deployed. / 放置后锚点相对实体位置（绳顶）的偏移。 */
    private static final TrackedData<Vector3f> ANCHOR_OFFSET =
            DataTracker.registerData(StaticRopeEntity.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Float> ROPE_LENGTH =
            DataTracker.registerData(StaticRopeEntity.class, TrackedDataHandlerRegistry.FLOAT);
    /** The block face the core went into, for drawing the device upright on it. / 钢芯插入的方块面，用于把装置立在该面上绘制。 */
    private static final TrackedData<Byte> ANCHOR_FACE =
            DataTracker.registerData(StaticRopeEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final State[] STATES = State.values();
    private static final int BREAK_PARTICLES_PER_BLOCK = 2;

    private @Nullable UUID ownerUuid;
    private int stateTicks;

    public StaticRopeEntity(EntityType<? extends StaticRopeEntity> type, World world) {
        super(type, world);
        noClip = true;
    }

    /** A deployer thrown by {@code owner} from its eyes along its look. / {@code owner} 从眼部沿视线投出的放置器。 */
    public static StaticRopeEntity thrown(World world, PlayerEntity owner) {
        StaticRopeEntity rope = new StaticRopeEntity(SparkDlcEntities.staticRope(), world);
        rope.ownerUuid = owner.getUuid();
        Vec3d eye = owner.getEyePos();
        Vec3d velocity = owner.getRotationVec(1.0F).multiply(StaticRopeRules.THROW_SPEED);
        rope.refreshPositionAndAngles(eye.x, eye.y - 0.1, eye.z, owner.getYaw(), 0.0F);
        rope.setVelocity(velocity);
        return rope;
    }

    /**
     * A rope already deployed: core from {@code anchor} to {@code top}, rope of {@code ropeLength} below the top.
     * 已放置的绳索：钢芯从 {@code anchor} 到 {@code top}，绳顶以下绳长 {@code ropeLength}。
     */
    public static StaticRopeEntity planted(World world, PlayerEntity owner, Vec3d anchor, Direction face, Vec3d top,
                                           double ropeLength) {
        StaticRopeEntity rope = new StaticRopeEntity(SparkDlcEntities.staticRope(), world);
        rope.ownerUuid = owner.getUuid();
        rope.refreshPositionAndAngles(top.x, top.y, top.z, owner.getYaw(), 0.0F);
        rope.deploy(anchor, face, top, ropeLength);
        return rope;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(STATE, (byte) State.FLYING.ordinal());
        builder.add(ANCHOR_OFFSET, new Vector3f());
        builder.add(ROPE_LENGTH, 0.0F);
        builder.add(ANCHOR_FACE, (byte) Direction.UP.getId());
    }

    public State getState() {
        int raw = dataTracker.get(STATE);
        return raw >= 0 && raw < STATES.length ? STATES[raw] : State.FLYING;
    }

    public boolean isDeployed() {
        return getState() == State.DEPLOYED;
    }

    /** The rope top, the core's end; the entity's own position. / 绳顶，即钢芯末端；也是实体自身的位置。 */
    public Vec3d getRopeTop() {
        return getPos();
    }

    /** Where the core went into the block. / 钢芯插入方块的位置。 */
    public Vec3d getAnchor() {
        return getPos().add(new Vec3d(dataTracker.get(ANCHOR_OFFSET)));
    }

    /** Rope below the top, 0 while flying. / 绳顶以下的绳长，飞行中为 0。 */
    public double getRopeLength() {
        return dataTracker.get(ROPE_LENGTH);
    }

    /** The block face the core went into (UP while flying). / 钢芯插入的方块面（飞行中为 UP）。 */
    public Direction getAnchorFace() {
        return Direction.byId(dataTracker.get(ANCHOR_FACE));
    }

    public double getRopeBottomY() {
        return getY() - getRopeLength();
    }

    public @Nullable UUID getOwnerUuid() {
        return ownerUuid;
    }

    @Override
    public void tick() {
        super.tick();
        World world = getWorld();
        if (world.isClient()) {
            // Client prediction of a flying deployer; the server's position updates correct it. It stops at the first
            // block, so a fast throw is never drawn inside a wall while the server's deploy is on its way.
            // 客户端预测飞行中的放置器；由服务端位置更新校正。预测在第一个方块处停下，使高速投出的放置器在服务端放置
            // 消息到达之前不会被画进墙里。
            if (getState() == State.FLYING) {
                Vec3d start = getPos();
                BlockHitResult hit = world.raycast(new RaycastContext(start, start.add(getVelocity()),
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    setPosition(hit.getPos());
                    setVelocity(Vec3d.ZERO);
                    return;
                }
                setPosition(start.add(getVelocity()));
                setVelocity(getVelocity().multiply(StaticRopeRules.THROW_DRAG).subtract(0.0, StaticRopeRules.THROW_GRAVITY, 0.0));
            }
            return;
        }
        if (isRemoved()) {
            return;
        }
        stateTicks++;
        if (getState() == State.FLYING) {
            tickFlight();
        } else if (stateTicks >= StaticRopeRules.LIFETIME_TICKS) {
            breakApart();
        }
    }

    private void tickFlight() {
        if (stateTicks > StaticRopeRules.MAX_FLIGHT_TICKS || getY() < getWorld().getBottomY() - 16) {
            breakApart();
            return;
        }
        Vec3d start = getPos();
        Vec3d velocity = getVelocity();
        Vec3d end = start.add(velocity);
        // Blocks only; entities never stop it. / 只检测方块，实体挡不住它。
        BlockHitResult hit = getWorld().raycast(new RaycastContext(
                start, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            setPosition(hit.getPos());
            if (isMapWall(getWorld().getBlockState(hit.getBlockPos()))) {
                // Invisible map walls (vanilla barrier, Wathe barrier panel and light barrier) take no core.
                // 地图隐形墙（原版屏障、Wathe 屏障板与光照屏障）插不进钢芯。
                breakApart();
                return;
            }
            Vec3d anchor = hit.getPos().add(Vec3d.of(hit.getSide().getVector()).multiply(StaticRopeRules.FACE_LIFT));
            Vec3d top = coreEnd(getWorld(), anchor, StaticRopeRules.thrownCoreDirection(hit.getSide(), velocity), this);
            setPosition(top);
            setVelocity(Vec3d.ZERO);
            deploy(anchor, hit.getSide(), top, ropeLengthBelow(getWorld(), top, this));
            getWorld().playSound(null, anchor.x, anchor.y, anchor.z,
                    SoundEvents.BLOCK_CHAIN_PLACE, SoundCategory.PLAYERS, 1.0F, 0.8F);
            return;
        }
        setPosition(end);
        setVelocity(velocity.multiply(StaticRopeRules.THROW_DRAG).subtract(0.0, StaticRopeRules.THROW_GRAVITY, 0.0));
    }

    private void deploy(Vec3d anchor, Direction face, Vec3d top, double ropeLength) {
        dataTracker.set(ANCHOR_OFFSET, anchor.subtract(top).toVector3f());
        dataTracker.set(ANCHOR_FACE, (byte) face.getId());
        dataTracker.set(ROPE_LENGTH, (float) Math.max(0.0, ropeLength));
        dataTracker.set(STATE, (byte) State.DEPLOYED.ordinal());
        stateTicks = 0;
    }

    /**
     * Ends the rope with the item-break effect along its whole length: the deployer's item particles and the vanilla
     * item-break sound. Server only; the entity is gone afterwards.
     * 以物品损坏特效结束绳索：沿整根绳子散出放置器的物品碎屑粒子并播放原版物品损坏音效。仅服务端；之后实体即被移除。
     */
    public void breakApart() {
        if (isRemoved()) {
            return;
        }
        if (getWorld() instanceof ServerWorld world) {
            ItemStackParticleEffect particle = new ItemStackParticleEffect(
                    ParticleTypes.ITEM, new ItemStack(SparkDlcItems.staticRopeDeployer()));
            Vec3d anchor = isDeployed() ? getAnchor() : getPos();
            world.spawnParticles(particle, anchor.x, anchor.y, anchor.z, 8, 0.1, 0.1, 0.1, 0.05);
            double length = isDeployed() ? getRopeLength() : 0.0;
            int count = (int) Math.ceil(length * BREAK_PARTICLES_PER_BLOCK);
            for (int i = 0; i < count; i++) {
                double y = getY() - length * (i + 0.5) / count;
                world.spawnParticles(particle, getX(), y, getZ(), 1, 0.05, 0.1, 0.05, 0.02);
            }
            world.playSound(null, anchor.x, anchor.y, anchor.z,
                    SoundEvents.ENTITY_ITEM_BREAK, SoundCategory.PLAYERS, 0.8F, 0.8F + world.random.nextFloat() * 0.4F);
        }
        discard();
    }

    /**
     * End of a core that grows from {@code anchor} along {@code direction} for {@link StaticRopeRules#CORE_LENGTH},
     * stopped just short of the first block in the way.
     * 从 {@code anchor} 沿 {@code direction} 伸出 {@link StaticRopeRules#CORE_LENGTH} 的钢芯末端，遇到第一个阻挡方块时停在其前方。
     */
    public static Vec3d coreEnd(World world, Vec3d anchor, Vec3d direction, Entity source) {
        Vec3d end = anchor.add(direction.multiply(StaticRopeRules.CORE_LENGTH));
        BlockHitResult hit = world.raycast(new RaycastContext(
                anchor, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, source));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return end;
        }
        Vec3d stop = hit.getPos().subtract(direction.multiply(StaticRopeRules.FACE_LIFT));
        // Never behind the anchor. / 不会退到锚点之后。
        return stop.subtract(anchor).dotProduct(direction) > 0.0 ? stop : anchor;
    }

    /**
     * Rope hanging straight down from {@code top} until the first block that stops it, at most
     * {@link StaticRopeRules#MAX_ROPE_LENGTH}.
     * 从 {@code top} 垂直下垂、直到第一个挡住它的方块为止的绳长，最多 {@link StaticRopeRules#MAX_ROPE_LENGTH}。
     */
    public static double ropeLengthBelow(World world, Vec3d top, Entity source) {
        Vec3d bottom = top.subtract(0.0, StaticRopeRules.MAX_ROPE_LENGTH, 0.0);
        BlockHitResult hit = world.raycast(new RaycastContext(
                top, bottom, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, source));
        return hit.getType() == HitResult.Type.BLOCK ? Math.max(0.0, top.y - hit.getPos().y)
                : StaticRopeRules.MAX_ROPE_LENGTH;
    }

    public static boolean isMapWall(BlockState state) {
        return state.isOf(Blocks.BARRIER) || state.isOf(WatheBlocks.BARRIER_PANEL) || state.isOf(WatheBlocks.LIGHT_BARRIER);
    }

    /** The whole rope, so the renderer keeps drawing it while only part of it is on screen. / 整根绳索，使其只有一部分在屏幕内时仍会绘制。 */
    @Override
    public Box getVisibilityBoundingBox() {
        if (!isDeployed()) {
            return super.getVisibilityBoundingBox();
        }
        Vec3d anchor = getAnchor();
        return new Box(anchor, getPos()).union(new Box(getX(), getRopeBottomY(), getZ(), getX(), getY(), getZ()))
                .expand(0.5);
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 128.0 * 128.0;
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
