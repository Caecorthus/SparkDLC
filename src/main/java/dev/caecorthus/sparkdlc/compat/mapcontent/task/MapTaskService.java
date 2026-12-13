package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapContentBlocks;
import dev.caecorthus.sparkdlc.economy.RoleEconomyService;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** Server-authoritative scene-task lifecycle and completion, separate from native enum events. */
public final class MapTaskService {
    private static final Map<ServerWorld, NbtCompound> CONFIG = new IdentityHashMap<>();
    private static final Map<ServerWorld, UUID> ROUNDS = new IdentityHashMap<>();
    private static boolean registered;
    private MapTaskService() { }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        MapMinigameService.register();
        MapTaskPointEditor.register();
        ResetPlayer.EVENT.register(player -> { if (player instanceof ServerPlayerEntity server) clear(server); });
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> { if (world instanceof ServerWorld server) endRound(server); });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> { if (world instanceof ServerWorld server) endRound(server); });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> clear(player));
        ServerWorldEvents.UNLOAD.register((server, world) -> forgetWorld(world));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (var player : server.getPlayerManager().getPlayerList()) clear(player);
            CONFIG.clear(); ROUNDS.clear();
        });
    }
    public static void configureWorld(ServerWorld world, NbtCompound document) {
        if (!world.getServer().isOnThread()) throw new IllegalStateException("Task configuration requires the server thread");
        if (!MapTaskConfiguration.validate(document).isEmpty()) throw new IllegalArgumentException("Invalid map task settings");
        CONFIG.put(world, document.copy());
    }
    public static NbtCompound configuration(ServerWorld world) {
        var runtime = NativeSlimeWorld.find(world);
        if (runtime != null) return runtime.configDocument();
        var document = CONFIG.get(world);
        return document == null ? new NbtCompound() : document.copy();
    }
    static boolean taskEnabled(ServerWorld world, MapTaskConfiguration.TaskType type) {
        var runtime = NativeSlimeWorld.find(world);
        if (runtime != null) return runtime.taskEnabled(type);
        var document = CONFIG.get(world);
        return document == null ? type.nativeTask() && !type.optIn() : MapTaskConfiguration.taskEnabled(document, type);
    }
    private static boolean sceneTasksEnabled(ServerWorld world) {
        var runtime = NativeSlimeWorld.find(world);
        if (runtime != null) return runtime.sceneTasksEnabled();
        var document = CONFIG.get(world);
        return document != null && MapTaskConfiguration.sceneTasksEnabled(document);
    }
    public static void forgetWorld(ServerWorld world) { CONFIG.remove(world); ROUNDS.remove(world); MapTaskPoints.forget(world); }
    private static void endRound(ServerWorld world) {
        for (var player : world.getPlayers()) clear(player);
        ROUNDS.remove(world);
    }
    public static boolean eligible(ServerPlayerEntity player) {
        var game = GameWorldComponent.KEY.get(player.getServerWorld());
        var role = game.getRole(player);
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player) && !player.isCreative() && !player.isSpectator()
                && role != null && role.getMoodType() != Role.MoodType.NONE
                && !dev.caecorthus.sparkdlc.role.killer.natsume.NatsumePurpleTasks.hasPurple(player)
                && !dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime.holdsNormalTasks(player);
    }
    private static MapTaskPlayerComponent bind(ServerPlayerEntity player) {
        var state = MapTaskPlayerComponent.KEY.get(player);
        var world = player.getServerWorld();
        UUID round = ROUNDS.computeIfAbsent(world, ignored -> UUID.randomUUID());
        if (!round.equals(state.round) || !world.getRegistryKey().getValue().toString().equals(state.world)) {
            removeParcels(player);
            state.clearRound(); state.round = round; state.world = world.getRegistryKey().getValue().toString();
        }
        return state;
    }
    public static boolean assign(ServerPlayerEntity player, String type) {
        if (!eligible(player)) return false;
        MapTaskConfiguration.TaskType selected;
        try { selected = MapTaskConfiguration.TaskType.fromId(type); }
        catch (IllegalArgumentException invalid) { return false; }
        if (selected.nativeTask() || !taskEnabled(player.getServerWorld(), selected)) return false;
        var state = bind(player);
        if (state.task != null) return false;
        state.scene = type; state.task = UUID.randomUUID(); state.progress = 0; state.carrying = false;
        state.sync();
        return true;
    }
    public static boolean useTransport(ServerPlayerEntity player, BlockPos point, boolean end) {
        if (!eligible(player)) return false;
        var state = bind(player);
        if (!"transport".equals(state.scene) || state.task == null) {
            player.sendMessage(Text.translatable("message.sparkdlc.map_tasks.transport_unassigned"), true);
            return false;
        }
        if (!end) {
            if (state.carrying) return false;
            ItemStack parcel = new ItemStack(MapContentBlocks.transportPackageItem());
            NbtCompound identity = new NbtCompound();
            identity.putUuid("MapTask", state.task); identity.putUuid("MapTaskRound", state.round);
            identity.putString("MapTaskWorld", state.world); identity.putUuid("MapTaskOwner", player.getUuid());
            parcel.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(identity));
            if (!LimitedInventoryDelivery.insertInShownSlot(player, parcel)) return false;
            state.carrying = true; state.progress = 1; state.sync();
            return true;
        }
        if (!state.carrying || !validParcel(player.getMainHandStack(), player, state)) return false;
        removeParcels(player);
        complete(player, state);
        return true;
    }
    private static boolean validParcel(ItemStack stack, ServerPlayerEntity player, MapTaskPlayerComponent state) {
        if (!stack.isOf(MapContentBlocks.transportPackageItem())) return false;
        var component = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (component == null) return false;
        var data = component.copyNbt();
        return data.containsUuid("MapTask") && data.getUuid("MapTask").equals(state.task)
                && data.containsUuid("MapTaskRound") && data.getUuid("MapTaskRound").equals(state.round)
                && data.getString("MapTaskWorld").equals(state.world)
                && data.containsUuid("MapTaskOwner") && data.getUuid("MapTaskOwner").equals(player.getUuid());
    }
    private static void complete(ServerPlayerEntity player, MapTaskPlayerComponent state) {
        if (state.task == null) return;
        var taskType = MapTaskConfiguration.TaskType.fromId(state.scene);
        state.dropTask(); state.completed++;
        state.nextRefresh = player.getServerWorld().getTime() + MapTaskConfiguration.number(configuration(player.getServerWorld()),
                MapTaskConfiguration.NumberField.REFRESH_SECONDS) * 20L;
        var moodComponent = PlayerMoodComponent.KEY.get(player);
        var shop = dev.doctor4t.wathe.cca.PlayerShopComponent.KEY.get(player);
        float moodBefore = moodComponent.getMood();
        int balanceBefore = shop.getBalance();
        MapTaskRewards.awardBase(player, taskType);
        RoleEconomyService.onTaskComplete(player);
        state.sync();
        player.sendMessage(Text.translatable("message.sparkdlc.map_tasks.complete"), true);
        int moodGain = Math.round((moodComponent.getMood() - moodBefore) * 100.0F);
        int moneyGain = shop.getBalance() - balanceBefore;
        player.sendMessage(Text.translatable("message.sparkdlc.map_tasks.reward", moodGain, moneyGain), true);
    }
    private static void removeParcels(ServerPlayerEntity player) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            var stack = player.getInventory().getStack(slot);
            if (stack.isOf(MapContentBlocks.transportPackageItem()) && stack.contains(DataComponentTypes.CUSTOM_DATA)
                    && stack.get(DataComponentTypes.CUSTOM_DATA).copyNbt().containsUuid("MapTask"))
                player.getInventory().setStack(slot, ItemStack.EMPTY);
        }
    }
    public static boolean finishMinigame(ServerPlayerEntity player, String type) {
        if (!eligible(player)) return false;
        var state = bind(player);
        if (state.task == null || !("minigame:" + type).equals(state.scene)) return false;
        state.dropTask(); state.completed++;
        MapTaskRewards.awardBase(player, MapTaskConfiguration.TaskType.fromId("minigame:" + type));
        state.nextRefresh = player.getServerWorld().getTime() + MapTaskConfiguration.number(configuration(player.getServerWorld()), MapTaskConfiguration.NumberField.REFRESH_SECONDS) * 20L;
        state.sync(); return true;
    }
    /**
     * The protected reward endpoint of the sewer cleanup duty: whoever runs the cleanup calls this once per
     * completed act, and the player receives exactly the base reward of a finished {@code clean_debris} task
     * (coins, sanity where the role is real, and the minigame tokens) plus the economy listener every task
     * completion feeds. Protected means guarded rather than trusting: the caller cannot pick amounts, the
     * player must currently be an eligible task performer inside an active round, and a per-round cooldown of
     * {@link MapTaskConfiguration.NumberField#REFRESH_SECONDS} keeps repeated or automated calls from paying
     * faster than ordinary tasks could. / 下水道清灰职责的受保护奖励接口：清灰执行方每次完成清灰调用一次，
     * 玩家获得与完成一个 {@code clean_debris} 任务完全相等的基础奖励（金币、真实理智角色的理智，以及小游戏
     * 代币），并同样触发任务完成的经济监听。受保护意味着有防护而非信任调用方：金额不可挑选、玩家必须当前
     * 是活动回合内合格的任务执行者，且按回合以 {@link MapTaskConfiguration.NumberField#REFRESH_SECONDS} 为
     * 冷却，重复或自动化调用发奖不可能快过普通任务。
     */
    public static void rewardCleanup(ServerPlayerEntity player) {
        if (!eligible(player)) return;
        var world = player.getServerWorld();
        var state = bind(player);
        long now = world.getTime();
        if (state.cleanupRewardAt > now) return;
        long interval = MapTaskConfiguration.number(configuration(world), MapTaskConfiguration.NumberField.REFRESH_SECONDS) * 20L;
        state.cleanupRewardAt = now + Math.max(1, interval);
        MapTaskRewards.awardBase(player, MapTaskConfiguration.TaskType.CLEAN_DEBRIS);
        RoleEconomyService.onTaskComplete(player);
        state.sync();
    }
    public static boolean payTokens(ServerPlayerEntity player, int price, java.util.function.BooleanSupplier delivery) {
        var state = bind(player);
        if (price < 0 || state.tokens < price || !delivery.getAsBoolean()) return false;
        state.tokens -= price; state.sync(); return true;
    }
    public static UUID roundId(ServerPlayerEntity player) { return bind(player).round; }
    public static void waterDrawn(ServerPlayerEntity player) {
        var state = MapTaskPlayerComponent.KEY.get(player); state.waterDraws = Math.min(Long.MAX_VALUE - 1, state.waterDraws) + 1; state.sync();
    }
    public static void clear(ServerPlayerEntity player) {
        MapMinigameService.clearPlayer(player);
        removeParcels(player);
        var state = MapTaskPlayerComponent.KEY.get(player); state.clearRound(); state.sync();
    }
    public static void tick(ServerPlayerEntity player) {
        var world = player.getServerWorld();
        var game = GameWorldComponent.KEY.get(world);
        var current = MapTaskPlayerComponent.KEY.get(player);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()) {
            if (current.task != null || current.round != null) clear(player);
            return;
        }
        if (dev.caecorthus.sparkdlc.role.killer.natsume.NatsumePurpleTasks.hasPurple(player)
                || dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime.holdsNormalTasks(player)) {
            if (current.task != null) {
                removeParcels(player);
                current.dropTask();
                current.sync();
            }
            return;
        }
        if (!eligible(player)) return;
        var state = bind(player);
        if (state.task == null) {
            if (!sceneTasksEnabled(world)) return;
            long now = world.getTime();
            if (state.nextRefresh == 0) state.nextRefresh = now + MapTaskConfiguration.number(configuration(world), MapTaskConfiguration.NumberField.REFRESH_SECONDS) * 20L;
            if (now < state.nextRefresh) {
                // Keep indexing nearby sections incrementally, but only build the assignment pool
                // when a task can actually be selected.
                MapTaskPoints.scanLoaded(world, player.getBlockPos(), 1);
                return;
            }
            var available = MapTaskPoints.available(player);
            if (!available.isEmpty()) {
                java.util.Collections.rotate(available, player.getRandom().nextInt(available.size()));
                for (String type : available) if (assign(player, type)) break;
                state.nextRefresh = now + MapTaskConfiguration.number(configuration(world), MapTaskConfiguration.NumberField.REFRESH_SECONDS) * 20L;
            }
            return;
        }
        if (!"pray".equals(state.scene)) return;
        var hit = player.raycast(6.0, 1.0F, false);
        boolean looking = hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK
                && hit instanceof net.minecraft.util.hit.BlockHitResult blockHit
                && world.isChunkLoaded(blockHit.getBlockPos())
                && net.minecraft.registry.Registries.BLOCK.getId(world.getBlockState(blockHit.getBlockPos()).getBlock())
                        .equals(net.minecraft.util.Identifier.of("noellesroles", "scene_statue"));
        int before = state.progress;
        state.progress = looking ? state.progress + 1 : 0;
        if (state.progress >= 100) complete(player, state);
        else if (state.progress != before && (state.progress == 0 || state.progress % 5 == 0)) state.sync();
    }
}
