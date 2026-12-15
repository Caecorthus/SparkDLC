package dev.caecorthus.sparkdlc.role.civilian.fisher;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/** Round-start rod and Angler cleanup (pufferfish, catch pity); the spirit service owns Glimmerfish state.
 * 开局鱼竿与钓鱼佬清理（河豚、保底计数）；灵光状态归灵光服务。 */
public final class FisherLifecycleService {
    private static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("fisher_finish_initialize");
    private static boolean registered;
    private static @Nullable MinecraftServer server;

    private FisherLifecycleService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerLifecycleEvents.SERVER_STARTED.register(started -> server = started);
        ServerLifecycleEvents.SERVER_STOPPING.register(FisherPufferfishService::sweepAll);
        ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> {
            FisherPufferfishService.clearTracking();
            FisherCatchPity.clearAll();
            server = null;
        });
        GameEvents.ON_GAME_START.register(mode -> {
            if (server != null) {
                FisherPufferfishService.sweepAll(server);
            }
        });
        // The Conscience trait's DEFAULT-phase compensation settles final roles before rods are granted.
        // 良知词条的 DEFAULT 阶段补偿先确定最终身份，然后才发鱼竿。
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                grantRoundStartRods(serverWorld, game);
            }
        });
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity && !FisherRules.isFisher(role)) {
                FisherPufferfishService.clearPlayer(player.getUuid());
            }
        });
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (victim != null && !SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
                FisherPufferfishService.clearPlayer(victim.getUuid());
            }
        });
        // Wathe's initializeGame resets the round's roster and finalizeGame every player of its own world, so the catch
        // pity is cleared per player there and never server-wide: a round stopped in one world leaves another alone.
        // Wathe 的 initializeGame 重置本局名单，finalizeGame 重置本世界每名玩家，因此保底计数在那里按玩家清除，从不全服清除：
        // 一个世界结束对局不会影响另一个世界正在进行的对局。
        ResetPlayer.EVENT.register(player -> {
            FisherPufferfishService.clearPlayer(player.getUuid());
            FisherCatchPity.clear(player.getUuid());
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                FisherPufferfishService.sweepAll(serverWorld.getServer());
            }
        });
        ServerDisconnectCleanup.register((player, server) -> {
            FisherPufferfishService.clearPlayer(player.getUuid());
            FisherCatchPity.clear(player.getUuid());
        });
    }

    private static void grantRoundStartRods(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!receivesRod(game.hasAnyRole(player), game.isPlayerDead(player.getUuid()), game.getRole(player))) {
                continue;
            }
            var inventory = player.getInventory();
            boolean hasRod = false;
            for (int slot = 0; slot < inventory.size(); slot++) {
                if (inventory.getStack(slot).isOf(SparkDlcItems.fishingRod())) {
                    hasRod = true;
                    break;
                }
            }
            if (!hasRod) {
                inventory.insertStack(new ItemStack(SparkDlcItems.fishingRod()));
            }
            FisherInventory.sync(player);
        }
    }

    /** STARTING is intentional; only this final-role phase grants a rod, never a mid-round assignment.
     * 此时仍是 STARTING；仅此最终身份阶段发放鱼竿，中途换职业不发放。 */
    static boolean receivesRod(boolean hasRole, boolean dead, @Nullable Role role) {
        return hasRole && !dead && FisherRules.isFisher(role);
    }
}
