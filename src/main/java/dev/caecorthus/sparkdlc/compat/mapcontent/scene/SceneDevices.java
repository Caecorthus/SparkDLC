/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles SceneGateBlockEntity,
 * WaterValveBlockEntity, WaterValveRegistry and CellarBlock, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Device updates change the original block states in place without replacing blocks.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.compat.mapcontent.OriginalCellarBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.OriginalSceneGateBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.OriginalWaterValveBlock;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** State transitions for the original gates, water valves and cellar hatches. */
final class SceneDevices {
    private static final int GATE_CHECK_INTERVAL = 10;
    private static final int VALVE_ROTATIONS = 3;

    private final ServerWorld world;
    private final List<BlockPos> gates;
    private final List<BlockPos> valves;
    private final List<BlockPos> cellars;

    private final Set<BlockPos> closedGates = new HashSet<>();
    private final Set<BlockPos> leakingValves = new HashSet<>();
    private final Map<BlockPos, Integer> rotations = new HashMap<>();
    private boolean sabotageWasActive;

    SceneDevices(ServerWorld world, List<BlockPos> gates, List<BlockPos> valves, List<BlockPos> cellars) {
        this.world = world;
        this.gates = List.copyOf(gates);
        this.valves = List.copyOf(valves);
        this.cellars = List.copyOf(cellars);
    }

    private boolean sabotageActive() {
        return WorldBlackoutComponent.KEY.get(world).isBlackoutActive() || SceneSabotage.isActive(world);
    }

    // ------------------------------------------------------------------------------------------------------------
    // Interaction / 交互
    // ------------------------------------------------------------------------------------------------------------

    boolean use(ServerPlayerEntity player, BlockPos pos) {
        if (cellars.contains(pos)) return useCellar(pos);
        if (valves.contains(pos)) return useValve(player, pos);
        return false;
    }

    private boolean useCellar(BlockPos pos) {
        var state = world.getBlockState(pos);
        return state.getBlock() instanceof OriginalCellarBlock cellar && cellar.tryOpen(world, pos, state);
    }

    private boolean useValve(ServerPlayerEntity player, BlockPos pos) {
        if (!leakingValves.contains(pos)) return false;
        int turns = rotations.getOrDefault(pos, 0) + 1;
        if (turns >= VALVE_ROTATIONS) {
            rotations.remove(pos);
            closeValve(pos);
            if (leakingValves.isEmpty()) {
                boolean independent = SceneSabotage.isActive(world);
                SceneSabotage.clear(world);
                if (independent) {
                    for (ServerPlayerEntity online : world.getPlayers()) {
                        online.sendMessage(Text.translatable("message.sparkdlc.scene.valve.all_closed"), false);
                    }
                }
            }
        } else {
            rotations.put(pos, turns);
            world.playSound(null, pos, SoundEvents.BLOCK_METAL_PRESSURE_PLATE_CLICK_ON, SoundCategory.BLOCKS,
                    0.7F, 0.6F + turns * 0.25F);
            world.spawnParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5,
                    6, 0.3, 0.2, 0.3, 0.02);
        }
        return true;
    }

    private void closeValve(BlockPos pos) {
        leakingValves.remove(pos);
        var state = world.getBlockState(pos);
        if (state.getBlock() instanceof OriginalWaterValveBlock) {
            // Repaired: inactive plus the closed flag that keeps the valve from leaking again.
            // 修复完成：撤销激活并置位 closed，水阀不再重新泄漏。
            world.setBlockState(pos, state.with(OriginalWaterValveBlock.ACTIVE, false)
                    .with(OriginalWaterValveBlock.CLOSED, true), Block.NOTIFY_ALL);
        }
        world.playSound(null, pos, SoundEvents.BLOCK_BEACON_DEACTIVATE, SoundCategory.BLOCKS, 1.0F, 1.4F);
        world.spawnParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                25, 0.4, 0.4, 0.4, 0.05);
    }

    // ------------------------------------------------------------------------------------------------------------
    // Tick / 每 tick
    // ------------------------------------------------------------------------------------------------------------

    void tick(List<ServerPlayerEntity> players) {
        long now = world.getTime();
        boolean sabotage = sabotageActive();

        if (!gates.isEmpty() && now % GATE_CHECK_INTERVAL == 0) {
            for (BlockPos pos : gates) {
                // Unloaded gates are left alone (no chunk loads from here); loaded ones are reconciled
                // against their real block state, so a gate restored closed also opens. / 未加载的闸门不碰
                // （这里不加载区块）；已加载的按真实方块状态对账，还原为关闭的闸门也会打开。
                if (!world.isChunkLoaded(pos)) continue;
                setGate(pos, sabotage || world.isReceivingRedstonePower(pos));
            }
        }

        if (!valves.isEmpty()) {
            if (sabotage) {
                for (BlockPos pos : valves) {
                    if (!sabotageWasActive && !leakingValves.contains(pos)) {
                        startLeak(pos);
                    }
                }
                if (now % 4 == 0) {
                    for (BlockPos pos : leakingValves) {
                        world.spawnParticles(ParticleTypes.FALLING_WATER, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                                3, 0.25, 0.1, 0.25, 0.02);
                        world.spawnParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5,
                                1, 0.35, 0.05, 0.35, 0.01);
                    }
                }
                if (now % 30 == 0) {
                    for (BlockPos pos : leakingValves) {
                        world.playSound(null, pos, SoundEvents.BLOCK_WATER_AMBIENT, SoundCategory.BLOCKS, 0.4F, 0.7F);
                    }
                }
            } else if (sabotageWasActive) {
                // Sabotage ended: the original clears active and closed on every valve, so a
                // repaired valve can leak again on the next sabotage. / 破坏结束：原版对每台水阀
                // 同时清除 active 与 closed，因此已修复的水阀在下一次破坏中可再次泄漏。
                for (BlockPos pos : List.copyOf(leakingValves)) {
                    leakingValves.remove(pos);
                    rotations.remove(pos);
                }
                for (BlockPos pos : valves) {
                    var state = world.getBlockState(pos);
                    if (state.getBlock() instanceof OriginalWaterValveBlock
                            && (state.get(OriginalWaterValveBlock.ACTIVE) || state.get(OriginalWaterValveBlock.CLOSED))) {
                        world.setBlockState(pos, state.with(OriginalWaterValveBlock.ACTIVE, false)
                                .with(OriginalWaterValveBlock.CLOSED, false), Block.NOTIFY_ALL);
                    }
                }
            }
        }
        sabotageWasActive = sabotage;
    }

    private void setGate(BlockPos pos, boolean closed) {
        var state = world.getBlockState(pos);
        if (state.getBlock() instanceof OriginalSceneGateBlock) {
            // The restored gate is one property write: closed renders a solid cube, open is
            // invisible and walk-through, exactly like the original block.
            // 还原闸门一次属性写入即可：closed 渲染为实心整格，升起隐形可穿，与原版方块一致。
            if (state.get(OriginalSceneGateBlock.CLOSED) != closed) {
                world.setBlockState(pos, state.with(OriginalSceneGateBlock.CLOSED, closed), Block.NOTIFY_ALL);
                closedGates.add(pos);
                if (!closed) closedGates.remove(pos);
                world.playSound(null, pos, closed ? SoundEvents.BLOCK_IRON_DOOR_CLOSE : SoundEvents.BLOCK_IRON_DOOR_OPEN,
                        SoundCategory.BLOCKS, 1.2F, closed ? 0.7F : 1.0F);
                world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.4, 0.5, 0.4, 0.1);
            } else {
                if (closed) closedGates.add(pos); else closedGates.remove(pos);
            }
        }
    }

    private void startLeak(BlockPos pos) {
        var state = world.getBlockState(pos);
        if (state.getBlock() instanceof OriginalWaterValveBlock
                && !state.get(OriginalWaterValveBlock.CLOSED) && !state.get(OriginalWaterValveBlock.ACTIVE)) {
            world.setBlockState(pos, state.with(OriginalWaterValveBlock.ACTIVE, true), Block.NOTIFY_ALL);
            leakingValves.add(pos);
        }
    }

    void close() {
        for (BlockPos pos : closedGates) {
            var state = world.getBlockState(pos);
            if (state.getBlock() instanceof OriginalSceneGateBlock && state.get(OriginalSceneGateBlock.CLOSED)) {
                world.setBlockState(pos, state.with(OriginalSceneGateBlock.CLOSED, false), Block.NOTIFY_ALL);
            }
        }
        for (BlockPos pos : leakingValves) {
            var state = world.getBlockState(pos);
            if (state.getBlock() instanceof OriginalWaterValveBlock) {
                world.setBlockState(pos, state.with(OriginalWaterValveBlock.ACTIVE, false)
                        .with(OriginalWaterValveBlock.CLOSED, false), Block.NOTIFY_ALL);
            }
        }
        closedGates.clear();
        leakingValves.clear();
        rotations.clear();
        SceneSabotage.clear(world);
    }
}
