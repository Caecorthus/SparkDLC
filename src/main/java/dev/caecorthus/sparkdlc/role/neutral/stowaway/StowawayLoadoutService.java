package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * Stowaway opening loadout: no room key or role letter. Runs after Wathe has handed out both
 * default items, in its own {@code ON_FINISH_INITIALIZE} phase ordered after the default one, like the other
 * role loadouts (final roles already assigned, round still STARTING).
 * 偷渡客开局移除房间钥匙与职业信件。与其他职业开局装备一样，在排于默认阶段之后的自有
 * {@code ON_FINISH_INITIALIZE} 阶段执行，此时 Wathe 已发放两件默认物品（最终职业已确定，对局仍为 STARTING）。
 */
public final class StowawayLoadoutService {
    private static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("stowaway_finish_initialize");
    private static boolean registered;

    private StowawayLoadoutService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                grantRoundStart(serverWorld, game);
            }
        });
    }

    static void grantRoundStart(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!StowawayRules.isStowaway(game.getRole(player)) || game.isPlayerDead(player.getUuid())) {
                continue;
            }
            stripDefaultStartingItems(player);
            StowawayPlayerComponent.KEY.get(player).open(world.getTime());
        }
    }

    /** Removes every room key and role letter, including the crafting grid. / 移除所有房间钥匙与职业信件，含合成格。 */
    private static void stripDefaultStartingItems(ServerPlayerEntity player) {
        int removed = player.getInventory().remove(
                stack -> stack.isOf(WatheItems.KEY) || stack.isOf(WatheItems.LETTER),
                Integer.MAX_VALUE,
                player.playerScreenHandler.getCraftingInput()
        );
        if (removed > 0) {
            player.currentScreenHandler.sendContentUpdates();
            player.playerScreenHandler.onContentChanged(player.getInventory());
        }
    }

}
