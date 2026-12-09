/*
 * Derived from StarRailExpress RoleInitialItems (the Maid Sakuya's starter revolver) at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.maidsakuya;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Maid Sakuya's starter revolver (StarRailExpress put Wathe's revolver in the role's initial items). Server only,
 * the Magic Apprentice's pattern: one Wathe revolver to a Maid Sakuya who holds none, at the round start on final roles
 * in an after-default {@code ON_FINISH_INITIALIZE} phase, and on a {@code RoleAssigned} to the role while the round is
 * ACTIVE (an admin role change, a Schrödinger's Cat drawing the shared Vigilante slot). "Holds no revolver" is the only
 * idempotence guard, so a repeated assignment never adds a second one. Nothing is ever taken away (iron rule "items are
 * never bound to a role").
 * 女仆长咲夜的开局左轮（StarRailExpress 把 Wathe 左轮放在该职业的初始物品中）。仅服务端，沿用魔法学徒的写法：给身上没有左轮的
 * 女仆长咲夜一把 Wathe 左轮，开局时按最终身份、在默认阶段之后的 {@code ON_FINISH_INITIALIZE} 阶段发放，以及在 ACTIVE 对局中通过
 * {@code RoleAssigned} 成为该职业时发放（管理员换职业、抽取共享义警警位的薛定谔之猫）。“身上没有左轮”是唯一的幂等判定，因此
 * 重复分配不会多给一把。从不收走任何东西（铁令“物品永远不绑定角色”）。
 */
public final class MaidSakuyaLoadoutService {
    /**
     * The role's own ON_FINISH_INITIALIZE phase, after the default one: roles are final there. Still STARTING.
     * 该职业自有的 ON_FINISH_INITIALIZE 阶段，排在默认阶段之后：此时身份已是最终身份。对局仍处于 STARTING。
     */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("maid_sakuya_finish_initialize");

    private static boolean registered;

    private MaidSakuyaLoadoutService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                grantRoundStartRevolvers(serverWorld, game);
            }
        });
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer && MaidSakuyaRules.isMaidSakuya(role)) {
                grantLateRevolver(serverPlayer);
            }
        });
    }

    static void grantRoundStartRevolvers(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            // The round is still STARTING here, so the running-state helper would reject every player.
            // 此时对局仍处于 STARTING，运行态判定会拒绝所有玩家。
            if (receivesRoundStartRevolver(game.hasAnyRole(player), game.isPlayerDead(player.getUuid()),
                    game.getRole(player))) {
                grantIfMissing(player);
            }
        }
    }

    /** Only a living final Maid Sakuya with a role. / 只有拥有身份且存活的最终女仆长咲夜。 */
    static boolean receivesRoundStartRevolver(boolean hasRole, boolean dead, @Nullable Role finalRole) {
        return hasRole && !dead && MaidSakuyaRules.isMaidSakuya(finalRole);
    }

    /**
     * Mid-round entry: a playing, living player who becomes a Maid Sakuya while the round is ACTIVE. Round-start
     * assignments (STARTING) wait for the final-role phase.
     * 中途入口：在 ACTIVE 对局中成为女仆长咲夜、参与且存活的玩家。开局分配（STARTING）等待最终身份阶段。
     */
    static void grantLateRevolver(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)) {
            grantIfMissing(player);
        }
    }

    private static void grantIfMissing(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        if (inventory.contains(stack -> stack.isOf(WatheItems.REVOLVER))) {
            return;
        }
        // Shown slot first (hotbar, then the limited inventory's second row), so it is in reach.
        // 优先放入显示栏位（快捷栏，再受限物品栏第二行），保证拿得到。
        ItemStack revolver = new ItemStack(WatheItems.REVOLVER);
        if (!LimitedInventoryDelivery.insertInShownSlot(player, revolver)) {
            inventory.insertStack(revolver);
        }
        inventory.markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }
}
