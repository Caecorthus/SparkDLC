/*
 * Port of StarRailExpress's io.wifi.starrailexpress.content.block.TrainCarvedPumpkinBlock,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CarvedPumpkinBlock;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Train jack o'lantern: the carved pumpkin's {@code facing} plus {@code lit} and {@code
 * active}, exactly the stored state family. It glows at 15 only while both flags are on — the
 * train-light contract of the source mod — and placing it never spawns a golem, which the
 * original suppresses by gutting the placement hook.
 * <p>
 * 列车南瓜灯：雕刻南瓜的 facing 加 lit 与 active，精确的存储状态族。仅当两个标记同真时发出 15 级
 * 光——源模组的列车灯契约——放置时绝不生成傀儡，原作通过掏空放置钩子抑制了这一点。
 */
public class OriginalTrainJackOLanternBlock extends CarvedPumpkinBlock {
    public static final BooleanProperty LIT = Properties.LIT;
    public static final BooleanProperty ACTIVE = BooleanProperty.of("active");

    public OriginalTrainJackOLanternBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(LIT, true).with(ACTIVE, true));
    }

    @Override
    public MapCodec<? extends CarvedPumpkinBlock> getCodec() {
        return null;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        super.appendProperties(builder);
        builder.add(LIT, ACTIVE);
    }

    /**
     * Golem spawning is suppressed entirely, exactly like the original's gutted placement hook.
     * 傀儡生成被完全抑制，与原作掏空的放置钩子一致。
     */
    @Override
    protected void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
    }
}
