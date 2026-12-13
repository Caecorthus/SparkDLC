/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles DustBlock CLEAN_DUST mechanics,
 * licensed GPL-3.0 by their authors; original: https://github.com/catmoon-train/StarRailExpress
 * Bare-hand cleaning reduces the dust layers on the original block.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.compat.mapcontent.OriginalDustBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;

/** In-place dust cleaning while the map enables the CLEAN_DUST scene task. */
final class SceneCleanup {
    private final ServerWorld world;
    private final List<BlockPos> spots;

    SceneCleanup(ServerWorld world, List<BlockPos> spots, NbtCompound settings) {
        this.world = world;
        this.spots = enabledInSettings(settings) ? List.copyOf(spots) : List.of();
    }

    boolean empty() {
        return spots.isEmpty();
    }

    static boolean enabledInSettings(NbtCompound settings) {
        NbtList list = settings.getList("enableSceneTask", NbtElement.STRING_TYPE);
        for (int i = 0; i < list.size(); i++) {
            if ("CLEAN_DUST".equalsIgnoreCase(list.getString(i))) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------------------
    // Interaction / 交互
    // ------------------------------------------------------------------------------------------------------------

    boolean use(ServerPlayerEntity player, BlockPos pos) {
        if (!spots.contains(pos)) return false;
        var state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof OriginalDustBlock) || state.get(OriginalDustBlock.DUST) <= 0) return false;
        int remaining = state.get(OriginalDustBlock.DUST) - 1;
        if (!world.setBlockState(pos, state.with(OriginalDustBlock.DUST, remaining), Block.NOTIFY_ALL)) return false;
        world.playSound(null, pos, SoundEvents.ITEM_BRUSH_BRUSHING_GENERIC, SoundCategory.BLOCKS, 1.0F, 1.0F);
        world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.3, 0.2, 0.3, 0.05);
        if (remaining == 0) {
            world.playSound(null, pos, SoundEvents.ITEM_BRUSH_BRUSHING_GRAVEL_COMPLETE, SoundCategory.BLOCKS, 1.0F, 1.2F);
            world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                    6, 0.3, 0.3, 0.3, 0.02);
            MapTaskService.rewardCleanup(player);
        }
        return true;
    }
}
