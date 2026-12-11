/*
 * Derived from StarRailExpress RoleInitialItems (Jotaro's starter bowen_badge) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.jotaro;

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
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Jotaro's start kit: one Ora Fist and nothing else (owner 2026-12-09: "初始不自带枪"). Server only, the Maid Sakuya's
 * pattern: to a Jotaro who holds none, at the round start on final roles in an after-default
 * {@code ON_FINISH_INITIALIZE} phase, and on a {@code RoleAssigned} to the role while the round is ACTIVE. "Holds no
 * fist" is the only idempotence guard. Nothing is ever taken away (iron rule): the fist is an item of no role.
 * 承太郎的开局物品：一个欧拉一拳，别无他物（所有者 2026-12-09：“初始不自带枪”）。仅服务端，沿用女仆长咲夜的写法：给身上没有的
 * 承太郎，开局时按最终身份、在默认阶段之后的 {@code ON_FINISH_INITIALIZE} 阶段发放，以及在 ACTIVE 对局中通过
 * {@code RoleAssigned} 成为该职业时发放。“身上没有欧拉一拳”是唯一的幂等判定。从不收走任何东西（铁令）：欧拉一拳不属于任何职业。
 */
public final class JotaroLoadoutService {
    /** After the default phase: roles are final there. Still STARTING. / 默认阶段之后：此时身份已最终确定。仍为 STARTING。 */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("jotaro_finish_initialize");

    private static boolean registered;

    private JotaroLoadoutService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                grantRoundStartFists(serverWorld, game);
            }
        });
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer && JotaroRules.isJotaro(role)) {
                grantLateFist(serverPlayer);
            }
        });
    }

    static void grantRoundStartFists(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            // Still STARTING here, so the running-state helper would reject every player.
            // 此时仍为 STARTING，运行态判定会拒绝所有玩家。
            if (receivesRoundStartFist(game.hasAnyRole(player), game.isPlayerDead(player.getUuid()),
                    game.getRole(player))) {
                grantIfMissing(player);
            }
        }
    }

    /** Only a living final Jotaro with a role. / 只有拥有身份且存活的最终承太郎。 */
    static boolean receivesRoundStartFist(boolean hasRole, boolean dead, @Nullable Role finalRole) {
        return hasRole && !dead && JotaroRules.isJotaro(finalRole);
    }

    /** Mid-round entry: a playing, living player who becomes a Jotaro while the round is ACTIVE. / 中途入口。 */
    static void grantLateFist(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)) {
            grantIfMissing(player);
        }
    }

    private static void grantIfMissing(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        if (inventory.contains(stack -> stack.isOf(SparkDlcItems.oraFist()))) {
            return;
        }
        // Shown slot first (hotbar, then the limited inventory's second row), so it is in reach.
        // 优先放入显示栏位（快捷栏，再受限物品栏第二行），保证拿得到。
        ItemStack fist = new ItemStack(SparkDlcItems.oraFist());
        if (!LimitedInventoryDelivery.insertInShownSlot(player, fist)) {
            inventory.insertStack(fist);
        }
        inventory.markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }
}
