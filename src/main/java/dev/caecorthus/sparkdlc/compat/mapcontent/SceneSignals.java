package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/** Pass-through actions, numbered exits and blackout outputs using the original scene blocks. */
final class SceneSignals {
    private record Trigger(int destination, int cooldown) { }
    private final ServerWorld world;
    private final Map<BlockPos, Trigger> triggers = new HashMap<>();
    private final Map<Integer, BlockPos> exits = new HashMap<>();
    private final Map<BlockPos, BlockPos> wires = new HashMap<>();
    private final Set<BlockPos> blackout = new HashSet<>();
    private final Set<BlockPos> powered = new HashSet<>();
    /** Outputs already reconciled once this round; an unseen one may carry a stale archived level. / 本局已对账过的输出；未见过的可能带着存档里的过期电平。 */
    private final Set<BlockPos> reconciled = new HashSet<>();
    private final Map<UUID, Long> next = new HashMap<>();

    SceneSignals(ServerWorld world, Map<BlockPos,NbtCompound> markers) {
        this.world = world;
        markers.forEach((pos, entry) -> {
            var e = entry.getCompound("originalEntity");
            String name = entry.getCompound("state").getString("Name");
            if (name.equals("starrailexpress:remote_redstone")) {
                var off = e.getCompound("target");
                BlockPos to = pos.add(off.getInt("x"), off.getInt("y"), off.getInt("z"));
                var target = markers.get(to);
                if (!pos.equals(to) && target != null && name.equals(target.getCompound("state").getString("Name"))) {
                    wires.put(pos, to);
                }
                return;
            }
            if (!name.equals("starrailexpress:entity_interaction_block")
                    && !name.equals("starrailexpress:entity_interaction_panel")) return;
            if (e.getBoolean("IsTeleportPoint") && e.getInt("TeleportPointId") > 0)
                exits.put(e.getInt("TeleportPointId"), pos);
            var conditions = e.getList("Conditions", 10);
            var actions = e.getList("Actions", 10);
            if (conditions.size() != 1 || actions.size() != 1) return;
            String condition = conditions.getCompound(0).getString("Type");
            var action = actions.getCompound(0);
            int cooldown = Math.clamp(e.getInt("CooldownTicks"), 1, 1200);
            switch (condition + ":" + action.getString("Type")) {
                case "PASS_THROUGH:TELEPORT" -> {
                    if (action.getInt("Value") > 0) triggers.put(pos, new Trigger(action.getInt("Value"), cooldown));
                }
                case "PASS_THROUGH:FORCE_KILL" -> triggers.put(pos, new Trigger(0, cooldown));
                case "IS_BLACKOUT:OUTPUT_REDSTONE" -> {
                    if (action.getInt("Value") == 15) blackout.add(pos);
                }
            }
        });
    }

    private boolean isTriggerBlock(BlockPos pos) {
        var block = world.getBlockState(pos).getBlock();
        return block instanceof OriginalEntityInteractionBlock || block instanceof OriginalEntityInteractionPanelBlock;
    }

    void tick(List<ServerPlayerEntity> players) {
        if (!blackout.isEmpty() || !wires.isEmpty()) updatePower(WorldBlackoutComponent.KEY.get(world).isBlackoutActive());
        if (triggers.isEmpty()) return;
        for (var player : players) {
            if (!GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator() || player.isCreative()) continue;
            Box bounds = player.getBoundingBox().contract(1.0e-5);
            for (var pos : BlockPos.iterate(BlockPos.ofFloored(bounds.minX, bounds.minY, bounds.minZ),
                    BlockPos.ofFloored(bounds.maxX, bounds.maxY, bounds.maxZ))) {
                var trigger = triggers.get(pos);
                if (trigger == null || !isTriggerBlock(pos)) continue;
                if (trigger.destination() == 0) {
                    MapHazardStrike.strike(player, true, null, MapContentBlocks.DEATH_FLAMETHROWER, true);
                    break;
                }
                var target = exits.get(trigger.destination());
                if (target == null || world.getTime() < next.getOrDefault(player.getUuid(), 0L)) continue;
                var dest = target.toBottomCenterPos();
                world.getChunk(target);
                if (!isTriggerBlock(target)
                        || !world.isSpaceEmpty(player, bounds.offset(dest.subtract(player.getPos())))) continue;
                player.stopRiding();
                player.requestTeleport(dest.x, dest.y, dest.z);
                player.fallDistance = 0;
                next.put(player.getUuid(), world.getTime() + trigger.cooldown());
                break;
            }
        }
    }

    void updatePower(boolean powerOut) {
        for (BlockPos pos : blackout) output(pos, powerOut);
        for (var wire : wires.entrySet()) {
            BlockPos from = wire.getKey();
            if (!world.isChunkLoaded(from)) continue;
            BlockPos to = wire.getValue();
            if (world.getBlockState(from).getBlock() instanceof OriginalRemoteRedstoneBlock) {
                powered.remove(from);
                syncRelay(from, to);
            }
        }
    }

    /**
     * Reconciles a restored relay pair: the source first settles its own {@code lit} from the
     * live neighborhood (its neighborUpdate writes it whenever blocks change, but a quiet
     * power source that never announced itself still needs the nudge), then the partner's
     * {@code triggered} must equal that level — the same invariant the original's delayed
     * remote sync holds, applied here through the original's own entry point.
     * 对账一对还原继电器：源端先按活跃邻域结算自身 lit（邻居变化时其 neighborUpdate 本会写入，
     * 但从未通报过自己的静默电源仍需要推一把），随后对端 triggered 必须等于该电平——即原版延迟
     * 远程同步维持的不变量，此处经原版自身的入口写入。
     */
    private void syncRelay(BlockPos from, BlockPos to) {
        BlockState source = world.getBlockState(from);
        if (!(source.getBlock() instanceof OriginalRemoteRedstoneBlock sourceRelay)) {
            return;
        }
        boolean live = world.isReceivingRedstonePower(from);
        if (!source.get(OriginalRemoteRedstoneBlock.TRIGGERED) && live != source.get(OriginalRemoteRedstoneBlock.LIT)) {
            sourceRelay.neighborUpdate(source, world, from, source.getBlock(), from.north(), false);
            source = world.getBlockState(from);
        }
        if (!world.isChunkLoaded(to)) return;
        BlockState target = world.getBlockState(to);
        if (!(target.getBlock() instanceof OriginalRemoteRedstoneBlock relay)) return;
        boolean lit = source.get(OriginalRemoteRedstoneBlock.LIT);
        if (target.get(OriginalRemoteRedstoneBlock.TRIGGERED) != lit) {
            relay.onRemoteTrigger(target, world, to, lit);
        }
    }

    private void output(BlockPos pos, boolean on) {
        if (!world.isChunkLoaded(pos) || reconciled.contains(pos) && powered.contains(pos) == on) return;
        reconciled.add(pos);
        var current = world.getBlockState(pos);
        Block block = current.getBlock();
        if (block instanceof OriginalEntityInteractionBlock || block instanceof OriginalEntityInteractionPanelBlock) {
            // Restored output: the powered property is the original redstone-output state.
            // 还原输出：powered 属性即原版红石输出态。
            if (current.get(Properties.POWERED) == on) {
                if (on) powered.add(pos); else powered.remove(pos);
                return;
            }
            if (world.setBlockState(pos, current.with(Properties.POWERED, on), Block.NOTIFY_ALL)) {
                world.updateComparators(pos, block);
                if (on) powered.add(pos); else powered.remove(pos);
            }
            return;
        }
        if (block instanceof OriginalRemoteRedstoneBlock relay) {
            // A restored relay reads the same write through its remote-trigger entry point.
            // 还原继电器经远程触发入口接受同一次写入。
            relay.onRemoteTrigger(current, world, pos, on);
            if (on) powered.add(pos); else powered.remove(pos);
            return;
        }
    }

    void close() {
        for (var pos : Set.copyOf(powered)) output(pos, false);
        next.clear();
        reconciled.clear();
    }
}
