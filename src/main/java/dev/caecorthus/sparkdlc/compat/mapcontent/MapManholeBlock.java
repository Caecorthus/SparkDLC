/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.scene.ManholeBlock
 * and ManholeBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The original's pray-key two-step confirm and
 * the role gate have no framework here: without a role system, every playing-alive survival
 * player (and any creative player) may travel, and travel happens directly on use — the honest
 * adaptation recorded in the module's report. The dwell suffocation and the one-minute cooldown
 * are fully live.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manhole cover: a stateless thin trapdoor slab (the attachments store no properties). Using it
 * teleports the player to the manhole nearest their look direction within 48 blocks, with smoke
 * and a short blindness; standing on one for ten seconds drowns them in
 * {@code sparkdlc:manhole_suffocation}, and after traveling they cannot re-enter for a minute
 * (checked only while a round runs, like the original).
 * <p>
 * 井盖：无状态的薄板方块（附件未存储任何属性）。右键沿视线方向传送到 48 格内另一个井盖，伴随烟雾与短暂
 * 致盲；在井盖上停留十秒会死于 sparkdlc:manhole_suffocation；传送后一分钟内无法再次使用（仅对局进行中检查，
 * 与原作一致）。
 */
public class MapManholeBlock extends Block implements BlockEntityProvider {
    public static final double TRAVEL_RANGE = 48.0;
    private static final long COOLDOWN_TICKS = 60 * 20;
    private static final Map<UUID, Long> cooldownUntil = new HashMap<>();
    /** Dwell seconds bookkeeping per player, transient by design. / 玩家停留时长簿记，刻意为瞬态。 */
    private static final Map<UUID, Integer> dwellTicks = new HashMap<>();
    private static final Map<UUID, BlockPos> dwellWhere = new HashMap<>();

    /** Ten seconds standing on the cover kills; six seconds in it starts warning. / 站上十秒致死，六秒起警告。 */
    public static final int DEATH_TICKS = 200;
    public static final int WARN_TICKS = 120;

    private static final VoxelShape SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 3.0, 16.0);

    public MapManholeBlock(Settings settings) {
        super(settings);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return MapContentBlocks.emptyPayloadEntity(MapContentBlocks.MANHOLE, pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClient || type != MapContentBlocks.entityType(MapContentBlocks.MANHOLE)) {
            return null;
        }
        return (w, p, s, entity) -> serverTick((ServerWorld) w, p);
    }

    /** Who may dive into the sewers without the original role framework. / 无原作职业框架下可以使用井盖的人。 */
    static boolean canTravel(PlayerEntity player) {
        return player.isCreative() || GameFunctions.isPlayerPlayingAndAlive(player)
                || GameFunctions.isPlayerAliveAndSurvival(player);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayerEntity serverPlayer) || !(world instanceof ServerWorld serverWorld)) {
            return ActionResult.CONSUME;
        }
        serverWorld.playSound(null, pos, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.6F, 0.7F);
        if (!canTravel(serverPlayer)) {
            return ActionResult.CONSUME;
        }
        if (MapLaserStrikeCenterBlock.roundActive(serverWorld)) {
            Long until = cooldownUntil.get(player.getUuid());
            if (until != null && serverWorld.getTime() < until) {
                long remainingSec = (until - serverWorld.getTime()) / 20;
                serverPlayer.sendMessage(Text.translatable("message.noellesroles.manhole.cooldown", remainingSec), true);
                return ActionResult.CONSUME;
            }
            cooldownUntil.remove(player.getUuid());
        }
        BlockPos target = findInLookDirection(serverWorld, serverPlayer, pos);
        if (target == null) {
            serverPlayer.sendMessage(Text.translatable("message.noellesroles.manhole.no_exit"), true);
            return ActionResult.CONSUME;
        }
        doTeleport(serverPlayer, target, serverWorld);
        return ActionResult.CONSUME;
    }

    /**
     * Finds the nearest other manhole within {@value #TRAVEL_RANGE} blocks in the player's look
     * direction (45° cone), the original's registry lookup reduced to a local scan.
     * 沿玩家视线方向（45° 锥内）寻找 48 格内最近的另一井盖，即原作注册表查找的本地扫描实现。
     */
    private static @Nullable BlockPos findInLookDirection(ServerWorld world, ServerPlayerEntity player, BlockPos from) {
        Vec3d look = player.getRotationVector().normalize();
        Vec3d eye = new Vec3d(from.getX() + 0.5, from.getY() + 0.5, from.getZ() + 0.5);
        int range = (int) TRAVEL_RANGE;
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.iterate(from.add(-range, -8, -range), from.add(range, 8, range))) {
            // Skip positions in chunks that are not loaded: a plain getBlockState would pull the
            // chunk in synchronously, and this scan crosses dozens of them on every right-click.
            // 跳过未加载区块中的位置：直接 getBlockState 会同步把区块拉进来，而本扫描每次右键
            // 横跨几十个区块。
            if (!world.isChunkLoaded(pos)) {
                continue;
            }
            if (pos.equals(from) || !(world.getBlockState(pos).getBlock() instanceof MapManholeBlock)) {
                continue;
            }
            Vec3d to = new Vec3d(pos.getX() + 0.5 - eye.x, pos.getY() + 0.5 - eye.y, pos.getZ() + 0.5 - eye.z);
            double length = to.length();
            if (length < 1.0 || length > TRAVEL_RANGE) {
                continue;
            }
            double cosine = to.normalize().dotProduct(look);
            if (cosine < 0.707) {
                continue;
            }
            if (length < bestDistance) {
                bestDistance = length;
                best = pos.toImmutable();
            }
        }
        return best;
    }

    private static void doTeleport(ServerPlayerEntity player, BlockPos target, ServerWorld world) {
        if (MapLaserStrikeCenterBlock.roundActive(world)) {
            cooldownUntil.put(player.getUuid(), world.getTime() + COOLDOWN_TICKS);
        }
        double sx = player.getX();
        double sy = player.getY() + 1.0;
        double sz = player.getZ();
        world.spawnParticles(ParticleTypes.LARGE_SMOKE, sx, sy, sz, 20, 0.3, 0.3, 0.3, 0.02);
        world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE,
                SoundCategory.BLOCKS, 0.9F, 1.2F);
        double tx = target.getX() + 0.5;
        double ty = target.getY() + 1.0;
        double tz = target.getZ() + 0.5;
        player.teleport(world, tx, ty, tz, player.getYaw(), player.getPitch());
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 12, 0, false, false, false));
        world.spawnParticles(ParticleTypes.LARGE_SMOKE, tx, ty, tz, 20, 0.3, 0.3, 0.3, 0.02);
        world.playSound(null, target, SoundEvents.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundCategory.BLOCKS, 0.9F, 0.9F);
    }

    private static void serverTick(ServerWorld world, BlockPos pos) {
        Box top = new Box(pos.up());
        List<ServerPlayerEntity> players = world.getEntitiesByClass(ServerPlayerEntity.class, top,
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator() && canTravel(p));
        // A player this cover once counted who is no longer on it starts over next time.
        // 曾被本井盖计数但已离开的玩家，下次从头计起。
        java.util.Iterator<Map.Entry<UUID, BlockPos>> claims = dwellWhere.entrySet().iterator();
        while (claims.hasNext()) {
            Map.Entry<UUID, BlockPos> claim = claims.next();
            if (!pos.equals(claim.getValue())) {
                continue;
            }
            boolean stillHere = false;
            for (ServerPlayerEntity player : players) {
                if (player.getUuid().equals(claim.getKey())) {
                    stillHere = true;
                    break;
                }
            }
            if (!stillHere) {
                dwellTicks.remove(claim.getKey());
                claims.remove();
            }
        }
        for (ServerPlayerEntity player : players) {
            UUID uuid = player.getUuid();
            int dwell;
            if (pos.equals(dwellWhere.get(uuid))) {
                dwell = dwellTicks.getOrDefault(uuid, 0) + 1;
            } else {
                dwell = 1;
            }
            dwellTicks.put(uuid, dwell);
            dwellWhere.put(uuid, pos.toImmutable());
            if (dwell >= DEATH_TICKS) {
                dwellTicks.remove(uuid);
                dwellWhere.remove(uuid);
                world.spawnParticles(ParticleTypes.BUBBLE_POP,
                        player.getX(), player.getY() + 0.5, player.getZ(), 20, 0.3, 0.02, 0.3, 0.02);
                MapHazardStrike.strike(player, true, null, MapContentBlocks.DEATH_MANHOLE, true);
            } else if (dwell >= WARN_TICKS && dwell % 10 == 0) {
                world.spawnParticles(ParticleTypes.BUBBLE_COLUMN_UP,
                        pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 6, 0.25, 0.05, 0.25, 0.0);
            }
        }
    }
}
