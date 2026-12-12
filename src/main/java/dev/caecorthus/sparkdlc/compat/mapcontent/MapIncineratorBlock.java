/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.scene.IncineratorBlock
 * and IncineratorBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC: the mouth faces FACING, knocked players are
 * sucked in, players inside the mouth burn to death with the kill attributed to their last attacker.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Incinerator trap: the mouth opens toward {@code facing} and breathes fire. Players knocked
 * toward the mouth (inward speed above the walking range) are sucked in; players inside the
 * mouth block burn and die of {@code sparkdlc:incinerator_pushed}, credited to their last
 * attacker within a 60-tick memory like the original.
 * <p>
 * 焚化炉机关：炉口朝 facing 方向吐火。被击退（朝炉口速度超过步行范围）的玩家被吸入；处于炉口格内的玩家
 * 燃烧并死于 sparkdlc:incinerator_pushed，并按原作在 60 tick 记忆内归击杀于最后的攻击者。
 */
public class MapIncineratorBlock extends Block implements BlockEntityProvider {
    /** Knockback threshold: walking is about 0.1, a hit knocks 0.35–0.9. / 击退阈值：步行约 0.1，受击约 0.35–0.9。 */
    private static final double KNOCKBACK_THRESHOLD = 0.22;
    private static final long LAST_HURT_TIMEOUT = 60;

    public MapIncineratorBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        // The mouth (facing) opens toward the placer. / 炉口（facing）朝向放置者。
        return getDefaultState().with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return MapContentBlocks.emptyPayloadEntity(MapContentBlocks.INCINERATOR, pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClient || type != MapContentBlocks.entityType(MapContentBlocks.INCINERATOR)) {
            return null;
        }
        return (w, p, s, entity) -> serverTick((ServerWorld) w, p, s);
    }

    private static void serverTick(ServerWorld world, BlockPos pos, BlockState state) {
        Direction facing = state.get(Properties.HORIZONTAL_FACING);
        BlockPos mouth = pos.offset(facing);
        Vec3d center = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);

        world.spawnParticles(ParticleTypes.FLAME,
                mouth.getX() + 0.5, mouth.getY() + 0.3, mouth.getZ() + 0.5, 3, 0.2, 0.2, 0.2, 0.01);

        List<ServerPlayerEntity> inMouth = world.getEntitiesByClass(ServerPlayerEntity.class, new Box(mouth),
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
        for (ServerPlayerEntity victim : inMouth) {
            victim.setFireTicks(100);
            world.spawnParticles(ParticleTypes.LAVA, victim.getX(), victim.getY() + 0.5, victim.getZ(),
                    15, 0.3, 0.5, 0.3, 0.05);
            world.playSound(null, mouth, SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.BLOCKS, 1.2F, 0.7F);
            ServerPlayerEntity killer = null;
            LivingEntity lastHurt = victim.getAttacker();
            if (lastHurt instanceof ServerPlayerEntity attacker
                    && world.getTime() - victim.getLastAttackedTime() < LAST_HURT_TIMEOUT) {
                killer = attacker;
            }
            MapHazardStrike.strike(victim, true, killer, MapContentBlocks.DEATH_INCINERATOR, true);
        }

        Box front = new Box(mouth).stretch(facing.getOffsetX(), 0, facing.getOffsetZ()).expand(0.4, 0.2, 0.4);
        List<ServerPlayerEntity> nearby = world.getEntitiesByClass(ServerPlayerEntity.class, front,
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
        for (ServerPlayerEntity victim : nearby) {
            Vec3d toMouth = new Vec3d(center.x - victim.getX(), 0, center.z - victim.getZ());
            if (toMouth.lengthSquared() < 1.0e-3) {
                continue;
            }
            Vec3d dir = toMouth.normalize();
            Vec3d velocity = victim.getVelocity();
            double inward = velocity.x * dir.x + velocity.z * dir.z;
            if (inward > KNOCKBACK_THRESHOLD) {
                victim.setVelocity(dir.x * 0.55, velocity.y, dir.z * 0.55);
                victim.velocityModified = true;
            }
        }
    }
}
