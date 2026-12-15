/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.scene.FogZoneBlock and
 * FogZoneBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The fog gameplay — blindness, warnings,
 * lost-in-fog death, push-out — is owned by the scene climate of a live round exactly like the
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
 * Fog zone: cloud ambience particles wherever it stands, everything else in the base class.
 * The translucent render layer is what the original registers for it, listed in
 * {@link OriginalSceneBlocks#translucentBlocks()}.
 * <p>
 * 雾区：立足处弥漫云雾粒子，其余均在基类。半透明渲染层是原作为其注册的层，列于
 * OriginalSceneBlocks.translucentBlocks()。
 */
public class OriginalFogZoneBlock extends OriginalZoneBlock {
    public OriginalFogZoneBlock(Settings settings) {
        super(settings);
    }

    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        double x = pos.getX() + random.nextDouble();
        double y = pos.getY() + random.nextDouble();
        double z = pos.getZ() + random.nextDouble();
        world.addParticle(ParticleTypes.CLOUD, x, y, z, 0.0, 0.0, 0.0);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /** Empty payload under {@code noellesroles:fog_zone}. / noellesroles:fog_zone 下的空载荷。 */
    public static class Entity extends EmptyEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.NR, OriginalSceneBlocks.FOG_ZONE), pos, state);
        }
    }
}
