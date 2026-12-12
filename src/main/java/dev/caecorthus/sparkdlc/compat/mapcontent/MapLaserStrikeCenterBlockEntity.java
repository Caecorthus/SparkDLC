/*
 * Behavioral port of StarRailExpress's LaserStrikeCenterBlockEntity, GPL-3.0 by its authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Fabric/Yarn port: exact historical NBT keys, per-entity self-driven scheduling tied to the
 * round lifecycle, warning phase then impact with radius-cylinder kills.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The strike center's persisted configuration and its runtime schedule: interval, radius,
 * per-round strike count, wall-breaking flag, sequence number and the linked chain positions.
 * Runtime state (strikes done, current warning, next allowed tick) is transient and resets with
 * each round start, exactly like the original resetForGame.
 * <p>
 * 轰击中心的持久化配置与运行时调度：间隔、半径、每局轰击次数、破墙标记、序列号与链接链坐标。
 * 运行时状态（已轰击次数、当前预警、下次允许时刻）是瞬态的，随每局开始重置，与原作的 resetForGame 一致。
 */
public class MapLaserStrikeCenterBlockEntity extends BlockEntity {
    /** Warning phase length: ten seconds. / 预警时长：十秒。 */
    public static final int WARNING_TICKS = 200;

    public static final int DEFAULT_INTERVAL_SECONDS = 60;
    public static final int DEFAULT_RADIUS = 4;
    public static final int DEFAULT_STRIKE_COUNT = 3;
    public static final int DEFAULT_SEQUENCE = 1;

    public static final int MAX_INTERVAL_SECONDS = 3600;
    public static final int MAX_RADIUS = 24;
    public static final int MAX_STRIKE_COUNT = 99;
    public static final int MAX_SEQUENCE = 99;

    private int intervalSeconds = DEFAULT_INTERVAL_SECONDS;
    private int radius = DEFAULT_RADIUS;
    private int strikeCount = DEFAULT_STRIKE_COUNT;
    private boolean breakBlocks;
    private int sequence = DEFAULT_SEQUENCE;
    private final Set<BlockPos> linked = new HashSet<>();

    // Runtime state, intentionally not persisted. / 运行时状态，刻意不持久化。
    private boolean wasRoundActive;
    private int strikesDone;
    private long nextAllowedTick;
    private long impactTick;

    public MapLaserStrikeCenterBlockEntity(BlockPos pos, BlockState state) {
        super(MapContentBlocks.laserStrikeCenterEntityType(), pos, state);
    }

    public int getIntervalSeconds() {
        return MathHelper.clamp(intervalSeconds, 1, MAX_INTERVAL_SECONDS);
    }

    public int getRadius() {
        return MathHelper.clamp(radius, 1, MAX_RADIUS);
    }

    public int getStrikeCount() {
        return MathHelper.clamp(strikeCount, 1, MAX_STRIKE_COUNT);
    }

    public boolean isBreakBlocks() {
        return breakBlocks;
    }

    public int getSequence() {
        return MathHelper.clamp(sequence, 1, MAX_SEQUENCE);
    }

    public void setConfig(int intervalSeconds, int radius, int strikeCount, boolean breakBlocks, int sequence) {
        this.intervalSeconds = MathHelper.clamp(intervalSeconds, 1, MAX_INTERVAL_SECONDS);
        this.radius = MathHelper.clamp(radius, 1, MAX_RADIUS);
        this.strikeCount = MathHelper.clamp(strikeCount, 1, MAX_STRIKE_COUNT);
        this.breakBlocks = breakBlocks;
        this.sequence = MathHelper.clamp(sequence, 1, MAX_SEQUENCE);
        markDirty();
    }

    public Set<BlockPos> linked() {
        return linked;
    }

    public void attachGroup(Set<BlockPos> group) {
        linked.clear();
        for (BlockPos pos : group) {
            if (!pos.equals(this.pos)) {
                linked.add(pos.toImmutable());
            }
        }
        markDirty();
    }

    public boolean isStriking() {
        return impactTick > 0L;
    }

    public boolean isExhausted() {
        return strikesDone >= getStrikeCount();
    }

    public Vec3d laserOrigin() {
        return new Vec3d(pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5);
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, MapLaserStrikeCenterBlockEntity center) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        boolean active = MapLaserStrikeCenterBlock.roundActive(serverWorld);
        long now = serverWorld.getTime();
        if (!active) {
            center.impactTick = 0L;
            center.wasRoundActive = false;
            return;
        }
        if (!center.wasRoundActive) {
            // A fresh round: the counters clear and the first strike waits a full interval.
            // 新的一局：计数清零，第一次轰击等满一个间隔。
            center.wasRoundActive = true;
            center.strikesDone = 0;
            center.impactTick = 0L;
            center.nextAllowedTick = now + center.getIntervalSeconds() * 20L;
        }
        if (center.impactTick > 0L) {
            if (now >= center.impactTick) {
                center.impactTick = 0L;
                center.impact(serverWorld);
            }
            return;
        }
        if (!center.isExhausted() && now >= center.nextAllowedTick) {
            center.beginStrike(serverWorld, now);
        }
    }

    private void beginStrike(ServerWorld world, long now) {
        this.strikesDone++;
        this.nextAllowedTick = now + getIntervalSeconds() * 20L;
        this.impactTick = now + WARNING_TICKS;
        // The warning ring: a pulsing smoke circle at the beam origin, one burst per half second.
        // 预警光圈：落点处每半秒一圈脉冲烟雾。
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI * 2 / 16;
            Vec3d origin = laserOrigin();
            world.spawnParticles(ParticleTypes.LARGE_SMOKE,
                    origin.x + Math.cos(angle) * getRadius(), origin.y - 1.0, origin.z + Math.sin(angle) * getRadius(),
                    1, 0.0, 0.0, 0.0, 0.0);
        }
        world.playSound(null, pos, SoundEvents.BLOCK_BEACON_AMBIENT, SoundCategory.BLOCKS, 2.0F, 1.6F);
    }

    private void impact(ServerWorld world) {
        Vec3d center = laserOrigin();
        int r = getRadius();
        world.playSound(null, pos, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.BLOCKS, 3.0F, 1.8F);
        world.playSound(null, pos, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.BLOCKS, 3.0F, 1.0F);
        world.spawnParticles(ParticleTypes.FLAME, center.x, center.y, center.z,
                Math.min(40 + r * 10, 160), r * 0.35, 0.5, r * 0.35, 0.05);
        // The beam itself: an end rod column the sky falls through. / 激光柱本体：末地烛光柱从天而降。
        for (int y = 0; y < 24; y += 2) {
            world.spawnParticles(ParticleTypes.END_ROD, center.x, center.y + y, center.z,
                    2, 0.05, 0.4, 0.05, 0.0);
        }
        killVictims(world, pos, r);
        if (breakBlocks) {
            breakNearbyGlass(world, pos, r);
        }
    }

    /**
     * Kills playing survival players inside the radius cylinder — the beam pierces walls.
     * 击杀半径圆柱内参与对局的生存玩家——激光穿墙。
     */
    private static void killVictims(ServerWorld world, BlockPos pos, int r) {
        double half = r + 0.5;
        Box box = new Box(
                pos.getX() + 0.5 - half, pos.getY() - 4.0, pos.getZ() + 0.5 - half,
                pos.getX() + 0.5 + half, pos.getY() + 64.0, pos.getZ() + 0.5 + half);
        double r2 = (double) r * r;
        for (ServerPlayerEntity player : world.getEntitiesByClass(ServerPlayerEntity.class, box, p -> p.isAlive())) {
            if (player.isSpectator() || player.isCreative()) {
                continue;
            }
            double dx = player.getX() - (pos.getX() + 0.5);
            double dz = player.getZ() - (pos.getZ() + 0.5);
            if (dx * dx + dz * dz > r2) {
                continue;
            }
            if (!GameFunctions.isPlayerAliveAndSurvival(player) && !GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            MapHazardStrike.strike(player, true, null, MapContentBlocks.DEATH_LASER, false);
        }
    }

    /**
     * The original's wall breaking ran through its own wall-break manager; the honest subset
     * here shatters fragile transparent blocks (glass panes and blocks) in the radius so the
     * stored flag has a real, observable effect without guessing at that framework.
     * <p>
     * 原作的破墙经由其专用破墙管理器；此处忠实的子集是击碎半径内的脆弱透明方块（玻璃板与玻璃块），
     * 让存储的标记产生真实可观察的效果，而不去揣测那套框架。
     */
    private static void breakNearbyGlass(ServerWorld world, BlockPos pos, int r) {
        for (BlockPos target : BlockPos.iterate(pos.add(-r, 0, -r), pos.add(r, 4, r))) {
            // Never pull a chunk in for glass sweeping: the scan crosses dozens of them and a
            // plain getBlockState would load each one synchronously. 绝不为了扫玻璃拉取区块：
            // 扫描横跨几十个区块，直接 getBlockState 会把它们全部同步加载进来。
            if (!world.isChunkLoaded(target)) {
                continue;
            }
            BlockState state = world.getBlockState(target);
            if (state.getBlock() instanceof net.minecraft.block.TransparentBlock
                    || state.getBlock() instanceof net.minecraft.block.PaneBlock) {
                world.breakBlock(target, true);
            }
        }
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        nbt.putInt("IntervalSeconds", intervalSeconds);
        nbt.putInt("Radius", radius);
        nbt.putInt("StrikeCount", strikeCount);
        nbt.putBoolean("BreakBlocks", breakBlocks);
        nbt.putInt("Sequence", sequence);
        NbtList list = new NbtList();
        for (BlockPos linkedPos : linked) {
            NbtCompound entry = new NbtCompound();
            entry.putInt("X", linkedPos.getX());
            entry.putInt("Y", linkedPos.getY());
            entry.putInt("Z", linkedPos.getZ());
            list.add(entry);
        }
        nbt.put("Linked", list);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        if (nbt.contains("IntervalSeconds")) {
            intervalSeconds = nbt.getInt("IntervalSeconds");
        }
        if (nbt.contains("Radius")) {
            radius = nbt.getInt("Radius");
        }
        if (nbt.contains("StrikeCount")) {
            strikeCount = nbt.getInt("StrikeCount");
        }
        if (nbt.contains("BreakBlocks")) {
            breakBlocks = nbt.getBoolean("BreakBlocks");
        }
        if (nbt.contains("Sequence")) {
            sequence = nbt.getInt("Sequence");
        }
        linked.clear();
        if (nbt.contains("Linked", NbtElement.LIST_TYPE)) {
            NbtList list = nbt.getList("Linked", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < list.size(); i++) {
                NbtCompound entry = list.getCompound(i);
                linked.add(new BlockPos(entry.getInt("X"), entry.getInt("Y"), entry.getInt("Z")));
            }
        }
    }

    @Override
    public @Nullable BlockEntityUpdateS2CPacket toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
        return createNbt(registryLookup);
    }
}
