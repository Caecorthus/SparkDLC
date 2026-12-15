/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.scene.PoisonZoneBlock and
 * PoisonZoneBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The poison gameplay — dwell tracking and
 * the thirty-second poisoning — is owned by the scene climate of a live round exactly like the
 * original block-entity ticker; the block keeps the original state family, geometry, rendering
 * contract and payload.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Poison zone: the original emits its custom poison particle on animation ticks; that particle
 * is not part of this mod, so the vanilla sneeze stands in — the same substitution the scene
 * climate makes for the region scatter. Translucent like the original registration.
 * <p>
 * 毒区：原作在动画 tick 喷出自定义毒气粒子；该粒子不属于本模组，以原版喷嚏粒子替代——与场景气候
 * 对区域散布的替代一致。半透明层与原作注册一致。
 */
public class OriginalPoisonZoneBlock extends OriginalZoneBlock {
    public OriginalPoisonZoneBlock(Settings settings) {
        super(settings);
    }

    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (random.nextInt(2) == 0) {
            double x = pos.getX() + random.nextDouble();
            double y = pos.getY() + random.nextDouble();
            double z = pos.getZ() + random.nextDouble();
            world.addParticle(ParticleTypes.SNEEZE, x, y, z, 0.0, 0.01, 0.0);
        }
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /** Empty payload under {@code noellesroles:poison_zone}. / noellesroles:poison_zone 下的空载荷。 */
    public static class Entity extends EmptyEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.NR, OriginalSceneBlocks.POISON_ZONE), pos, state);
        }
    }
}
