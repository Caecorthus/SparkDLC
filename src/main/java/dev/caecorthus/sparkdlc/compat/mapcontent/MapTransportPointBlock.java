/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.scene.TransportPointBlock,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. MapTaskService owns assignment, parcel identity,
 * pickup/delivery validation and exactly-once scene-task rewards.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Transport point: the {@code end} boolean splits start and end crates. Empty-handed use of a
 * start point hands over one transport package (never a second); using an end point with the
 * package in hand completes the server-owned assignment. Pickup and delivery require the player's
 * assigned task and server-owned parcel identity.
 * <p>
 * 运输点：end 布尔区分起点箱与终点箱。已分配运输任务后空手右键起点领取身份包裹，
 * 手持同一任务的包裹右键终点交付，服务端只结算一次。
 */
public class MapTransportPointBlock extends Block {
    public static final BooleanProperty END = BooleanProperty.of("end");

    public MapTransportPointBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(END, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(END);
    }

    @Override
    protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos,
            PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!state.get(END)) return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!world.isClient && player instanceof ServerPlayerEntity serverPlayer) {
            dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService.useTransport(serverPlayer, pos, true);
        }
        return ItemActionResult.SUCCESS;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (state.get(END) || !player.getMainHandStack().isEmpty()) return ActionResult.PASS;
        if (!world.isClient && player instanceof ServerPlayerEntity serverPlayer) {
            dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService.useTransport(serverPlayer, pos, false);
        }
        return ActionResult.SUCCESS;
    }

    private static boolean hasPackageInInventory(PlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            if (player.getInventory().getStack(i).isOf(MapContentBlocks.transportPackageItem())) {
                return true;
            }
        }
        return false;
    }

    private static void removeAllPackages(PlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            if (player.getInventory().getStack(i).isOf(MapContentBlocks.transportPackageItem())) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
            }
        }
    }
}
