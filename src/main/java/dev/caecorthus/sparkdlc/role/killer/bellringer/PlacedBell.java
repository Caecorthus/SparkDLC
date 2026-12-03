package dev.caecorthus.sparkdlc.role.killer.bellringer;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.Blocks;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Bell Ringer's placed bell (shop item, 150 gold). A living Bell Ringer sets it on a solid block, where it stands
 * as a real vanilla bell; each Bell Ringer keeps one bell, and placing again replaces only their own. Every 10 s a
 * standing bell drains 0.10 sanity from living players within 15 blocks who are not of the killer faction and have
 * real sanity (the action-bar line tells them they heard it), even after its placer died. Any living player may ring
 * it for 75 gold: players within 15 blocks outside the killer faction get Slowness II for 10 s. A living player's
 * attack or a shared weapon trace breaks it. Bells are removed at round finalize and server stop; the positions are
 * also saved in {@link PlacedBellWorldComponent}, so a bell left by a crash is removed at the next server start or
 * round start (only if the block there is still a bell).
 * 敲钟人的放置钟（商店物品，150 金币）。存活的敲钟人将其放在实心方块上，成为一口真正的原版钟；每位敲钟人各保有一口，
 * 再次放置只替换自己的那口。立着的钟每 10 秒对 15 格内、非杀手阵营且拥有真实理智的存活玩家扣除 0.10 理智（动作栏提示听到钟声），
 * 放置者死后依然生效。任何存活玩家都可花 75 金币敲响它：15 格内非杀手阵营的玩家获得 10 秒缓慢 II。存活玩家攻击或共享武器射线
 * 击中会打碎它。钟在回合收尾与关服时移除；位置同时保存在 {@link PlacedBellWorldComponent} 中，崩溃遗留的钟会在下次启动服务器
 * 或下次开局时移除（仅当该处方块仍是钟）。
 */
public final class PlacedBell {
    public static final int RING_COST = 75;
    private static final double RANGE = 15;

    private PlacedBell() {}

    static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(world instanceof ServerWorld server) || !(player instanceof ServerPlayerEntity actor)) {
                return ActionResult.PASS;
            }
            if (bellAt(server, hit.getBlockPos()) != null) {
                ring(actor, server, hit.getBlockPos());
                return ActionResult.SUCCESS;
            }
            ItemStack stack = player.getStackInHand(hand);
            if (!stack.isOf(SparkDlcItems.placedBell())) return ActionResult.PASS;
            GameWorldComponent game = GameWorldComponent.KEY.get(world);
            if (!GameFunctions.isPlayerPlayingAndAlive(actor) || !BellRingerRules.isBellRinger(game.getRole(actor))) {
                return ActionResult.FAIL;
            }
            BlockPos pos = hit.getBlockPos().offset(hit.getSide());
            if (!world.getBlockState(pos).isAir() || !world.getBlockState(pos.down()).isSolidBlock(world, pos.down())) {
                return ActionResult.FAIL;
            }
            if (!server.setBlockState(pos, Blocks.BELL.getDefaultState())) return ActionResult.FAIL;
            // Only this placer's previous bell goes; other Bell Ringers keep theirs. / 只移除该放置者之前的钟，其他敲钟人的钟保留。
            remove(server, actor.getUuid());
            bells(server).put(actor.getUuid(), new PlacedBellWorldComponent.Bell(pos.toImmutable(), world.getTime() + 200));
            stack.decrement(1);
            PlacedBellWorldComponent.KEY.sync(server);
            return ActionResult.SUCCESS;
        });
        AttackBlockCallback.EVENT.register((player, world, hand, pos, side) -> {
            if (world.isClient && GameFunctions.isPlayerPlayingAndAlive(player)
                    && PlacedBellWorldComponent.KEY.get(world).containsClientPosition(pos)
                    && world.getBlockState(pos).isOf(Blocks.BELL)) {
                return ActionResult.SUCCESS;
            }
            if (world instanceof ServerWorld server && GameFunctions.isPlayerPlayingAndAlive(player)
                    && destroy(server, pos)) return ActionResult.SUCCESS;
            return ActionResult.PASS;
        });
        ServerTickEvents.END_WORLD_TICK.register(PlacedBell::tick);
        // A crash or unclean unload skips the two removals below; the saved positions are cleaned here instead.
        // 崩溃或非正常卸载会跳过下面两处移除；改由此处按保存的位置清理。
        ServerLifecycleEvents.SERVER_STARTED.register(server -> server.getWorlds().forEach(PlacedBell::removeAll));
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld server) removeAll(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> server.getWorlds().forEach(PlacedBell::removeAll));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld server) removeAll(server);
        });
    }

    /** The shared weapon trace reached this block without an earlier entity hit.
     * 共享武器射线击中了此方块，且途中没有先击中实体。 */
    public static void gunHit(ServerWorld world, BlockPos pos) {
        destroy(world, pos);
    }

    private static Map<UUID, PlacedBellWorldComponent.Bell> bells(ServerWorld world) {
        return PlacedBellWorldComponent.KEY.get(world).bells();
    }

    /** The placer of the standing placed bell at {@code pos}, or null. / {@code pos} 处立着的放置钟的放置者，没有则为 null。 */
    private static @Nullable UUID bellAt(ServerWorld world, BlockPos pos) {
        if (!world.getBlockState(pos).isOf(Blocks.BELL)) return null;
        for (var entry : bells(world).entrySet()) {
            if (entry.getValue().pos().equals(pos)) return entry.getKey();
        }
        return null;
    }

    private static void tick(ServerWorld world) {
        Map<UUID, PlacedBellWorldComponent.Bell> bells = bells(world);
        if (bells.isEmpty()) return;
        long now = world.getTime();
        Iterator<Map.Entry<UUID, PlacedBellWorldComponent.Bell>> it = bells.entrySet().iterator();
        boolean removed = false;
        while (it.hasNext()) {
            var entry = it.next();
            PlacedBellWorldComponent.Bell bell = entry.getValue();
            if (!world.getBlockState(bell.pos()).isOf(Blocks.BELL)) {
                it.remove();
                removed = true;
                continue;
            }
            if (now < bell.nextPulse()) continue;
            entry.setValue(new PlacedBellWorldComponent.Bell(bell.pos(), now + 200));
            ServerPlayerEntity owner = world.getPlayerByUuid(entry.getKey()) instanceof ServerPlayerEntity player ? player : null;
            BellRingerBuffs.drain(world, Vec3d.ofCenter(bell.pos()), RANGE, 0.10F, owner, true);
        }
        if (removed) PlacedBellWorldComponent.KEY.sync(world);
    }

    private static void ring(ServerPlayerEntity actor, ServerWorld world, BlockPos pos) {
        if (!GameFunctions.isPlayerPlayingAndAlive(actor)) return;
        PlayerShopComponent wallet = PlayerShopComponent.KEY.get(actor);
        if (wallet.getBalance() < RING_COST) {
            actor.sendMessage(net.minecraft.text.Text.translatable("message.sparkdlc.placed_bell.poor", RING_COST), true);
            return;
        }
        wallet.addToBalance(-RING_COST);
        if (world.getBlockEntity(pos) instanceof net.minecraft.block.entity.BellBlockEntity bell) {
            bell.activate(actor.getHorizontalFacing());
            world.playSound(null, pos, net.minecraft.sound.SoundEvents.BLOCK_BELL_USE,
                    net.minecraft.sound.SoundCategory.BLOCKS, 2.0F, 1.0F);
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (GameFunctions.isPlayerPlayingAndAlive(player) && !BellRingerBuffs.killerFaction(player, game)
                    && player.getPos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= RANGE * RANGE) {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 200, 1, false, false, true), actor);
            }
        }
    }

    private static boolean destroy(ServerWorld world, BlockPos pos) {
        UUID owner = bellAt(world, pos);
        if (owner == null) return false;
        remove(world, owner);
        PlacedBellWorldComponent.KEY.sync(world);
        return true;
    }

    private static void remove(ServerWorld world, UUID owner) {
        PlacedBellWorldComponent.Bell bell = bells(world).remove(owner);
        if (bell != null && world.getBlockState(bell.pos()).isOf(Blocks.BELL)) {
            world.removeBlock(bell.pos(), false);
        }
    }

    /** Removes every remembered bell; a position whose block is no longer a bell is only forgotten.
     * 移除所有记录的钟；方块已不是钟的位置只会被遗忘。 */
    private static void removeAll(ServerWorld world) {
        if (bells(world).isEmpty()) return;
        for (UUID owner : List.copyOf(bells(world).keySet())) {
            remove(world, owner);
        }
        PlacedBellWorldComponent.KEY.sync(world);
    }
}
