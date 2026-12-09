/*
 * Derived from StarRailExpress RoleInitialItems (the Furandoru crowbar) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Devil's Sister's starter item (owner text: "你开局自带撬棍。撬棍使用CD为10s"): one Destruction Crowbar. Server
 * only, the Maid Sakuya's pattern: to a sister who holds none, at the round start on final roles in an after-default
 * {@code ON_FINISH_INITIALIZE} phase, and on a {@code RoleAssigned} to the role while the round is ACTIVE (an admin
 * role change). "Holds no Destruction Crowbar" is the only idempotence guard, so a repeated assignment never adds a
 * second one. Nothing is ever taken away, and the crowbar works for whoever holds it (iron rule "items are never bound
 * to a role"): the role only decides who is handed one.
 * 恶魔之妹的开局物品（所有者原文：“你开局自带撬棍。撬棍使用CD为10s”）：一根破坏撬棍。仅服务端，沿用女仆长咲夜的写法：给身上没有
 * 破坏撬棍的恶魔之妹一根，开局时按最终身份、在默认阶段之后的 {@code ON_FINISH_INITIALIZE} 阶段发放，以及在 ACTIVE 对局中通过
 * {@code RoleAssigned} 成为该职业时发放（管理员换职业）。“身上没有破坏撬棍”是唯一的幂等判定，因此重复分配不会多给一根。从不收走
 * 任何东西，撬棍对任何持有者都有效（铁令“物品永远不绑定角色”）：职业只决定发给谁。
 */
public final class FurandoruLoadoutService {
    /**
     * The role's own ON_FINISH_INITIALIZE phase, after the default one: roles are final there. Still STARTING.
     * 该职业自有的 ON_FINISH_INITIALIZE 阶段，排在默认阶段之后：此时身份已是最终身份。对局仍处于 STARTING。
     */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("furandoru_finish_initialize");

    private static boolean registered;

    private FurandoruLoadoutService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                grantRoundStartCrowbars(serverWorld, game);
            }
        });
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer && FurandoruRules.isFurandoru(role)) {
                grantLateCrowbar(serverPlayer);
            }
        });
    }

    static void grantRoundStartCrowbars(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            // The round is still STARTING here, so the running-state helper would reject every player.
            // 此时对局仍处于 STARTING，运行态判定会拒绝所有玩家。
            if (receivesRoundStartCrowbar(game.hasAnyRole(player), game.isPlayerDead(player.getUuid()),
                    game.getRole(player))) {
                grantIfMissing(player);
            }
        }
    }

    /** Only a living final Devil's Sister with a role. / 只有拥有身份且存活的最终恶魔之妹。 */
    static boolean receivesRoundStartCrowbar(boolean hasRole, boolean dead, @Nullable Role finalRole) {
        return hasRole && !dead && FurandoruRules.isFurandoru(finalRole);
    }

    /**
     * Mid-round entry: a playing, living player who becomes a Devil's Sister while the round is ACTIVE. Round-start
     * assignments (STARTING) wait for the final-role phase.
     * 中途入口：在 ACTIVE 对局中成为恶魔之妹、参与且存活的玩家。开局分配（STARTING）等待最终身份阶段。
     */
    static void grantLateCrowbar(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)) {
            grantIfMissing(player);
        }
    }

    private static void grantIfMissing(ServerPlayerEntity player) {
        Item crowbar = SparkDlcItems.destructionCrowbar();
        PlayerInventory inventory = player.getInventory();
        if (inventory.contains(stack -> stack.isOf(crowbar))) {
            return;
        }
        // Shown slot first (hotbar, then the limited inventory's second row), so it is in reach.
        // 优先放入显示栏位（快捷栏，再受限物品栏第二行），保证拿得到。
        ItemStack stack = new ItemStack(crowbar);
        if (!LimitedInventoryDelivery.insertInShownSlot(player, stack)) {
            inventory.insertStack(stack);
        }
        inventory.markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }
}
