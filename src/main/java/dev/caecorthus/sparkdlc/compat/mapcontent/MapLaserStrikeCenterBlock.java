/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.scene.LaserStrikeCenterBlock
 * and LaserStrikeCenterBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. Scheduling is self-driven like the original's own
 * per-entity ticker: strikes only run while a Wathe round is ACTIVE; the LaserStrikeDirector's chained
 * sequencing is preserved through the persisted Sequence/Linked configuration but the cross-center
 * round-robin choreography of the original director is simplified to per-center independent timing.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Laser strike center: a stateless map fixture whose block entity persists the strike
 * configuration ({@code IntervalSeconds}, {@code Radius}, {@code StrikeCount},
 * {@code BreakBlocks}, {@code Sequence}, {@code Linked}) under the exact historical keys. While
 * a round runs, each center fires on its own interval: ten warning seconds, then the beam lands
 * and kills every playing survival player inside the radius cylinder of
 * {@code sparkdlc:laser_penetrate}. Creative-mode use reports the live configuration; the
 * original's configuration GUI is a client screen the DLC does not carry, so editing happens
 * through the stored NBT alone.
 * <p>
 * 激光轰击中心：无状态地图设施，方块实体以精确历史键持久化轰击配置。对局进行中各中心按自身间隔独立
 * 轰击：预警十秒后激光落地，半径圆柱内参与对局的生存玩家死于 sparkdlc:laser_penetrate。创造模式右键
 * 报告实时配置；原作的配置界面是 DLC 不携带的客户端屏幕，因此配置经存储 NBT 进行。
 */
public class MapLaserStrikeCenterBlock extends Block implements BlockEntityProvider {
    public MapLaserStrikeCenterBlock(Settings settings) {
        super(settings);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MapLaserStrikeCenterBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClient || type != MapContentBlocks.laserStrikeCenterEntityType()) {
            return null;
        }
        return (w, p, s, entity) -> MapLaserStrikeCenterBlockEntity.serverTick(w, p, s, (MapLaserStrikeCenterBlockEntity) entity);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!player.isCreative()) {
            return ActionResult.PASS;
        }
        if (!world.isClient && world.getBlockEntity(pos) instanceof MapLaserStrikeCenterBlockEntity center) {
            player.sendMessage(Text.translatable("block.noellesroles.laser_strike_center.config_tip",
                    center.getIntervalSeconds(), center.getRadius(), center.getStrikeCount(),
                    center.isBreakBlocks() ? 1 : 0, center.getSequence()).formatted(Formatting.YELLOW), true);
        }
        return ActionResult.SUCCESS;
    }

    /** Whether a Wathe round is running in this world. / 该世界是否正在跑 Wathe 对局。 */
    static boolean roundActive(World world) {
        GameWorldComponent component = GameWorldComponent.KEY.get(world);
        return component != null && component.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }
}
