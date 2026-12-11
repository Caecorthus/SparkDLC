package dev.caecorthus.sparkdlc.role.civilian.magicapprentice;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWands;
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
 * The Magic Apprentice's starter wand (StarRailExpress put the wand in the role's default items). Server only. One
 * fresh Apprentice Wand to a Magic Apprentice who holds none: at the round start on final roles, in an after-default
 * {@code ON_FINISH_INITIALIZE} phase (the USEC/Savior pattern), and on a {@code RoleAssigned} to the role while the
 * round is ACTIVE (an admin role change, a Schrödinger's Cat transformation, which draws from the shared Vigilante
 * slots). "Holds none" is the only idempotence guard, so a repeated assignment never adds a second wand. Nothing is ever
 * taken away: the wand is an item, so it stays with whoever holds it whatever their role (iron rule "items are never
 * bound to a role"); what happens to it on death is the wand's own rule.
 * 魔法学徒的开局法杖（StarRailExpress 将法杖放在该职业的默认物品中）。仅服务端。给身上没有法杖的魔法学徒一根新的见习法杖：
 * 开局时按最终身份、在默认阶段之后的 {@code ON_FINISH_INITIALIZE} 阶段发放（USEC/救世主模式），以及在 ACTIVE 对局中通过
 * {@code RoleAssigned} 成为该职业时发放（管理员换职业、从共享义警警位抽取的薛定谔之猫转化）。“身上没有法杖”是唯一的幂等
 * 判定，因此重复分配不会多给一根。从不收走任何东西：法杖是物品，无论持有者是什么职业都归其所有（铁令“物品永远不绑定角色”）；
 * 死亡时如何处理由法杖自身的规则决定。
 */
public final class MagicApprenticeLoadoutService {
    /**
     * The role's own ON_FINISH_INITIALIZE phase, after the default one: roles are final there (the Conscience trait's
     * compensation rewrote them before the announcement). Still STARTING.
     * 该职业自有的 ON_FINISH_INITIALIZE 阶段，排在默认阶段之后：此时身份已是最终身份（良心词条的补偿在公布前已改写身份）。
     * 对局仍处于 STARTING。
     */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("magic_apprentice_finish_initialize");

    private static boolean registered;

    private MagicApprenticeLoadoutService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                grantRoundStartWands(serverWorld, game);
            }
        });
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer && MagicApprenticeRules.isMagicApprentice(role)) {
                grantLateWand(serverPlayer);
            }
        });
    }

    static void grantRoundStartWands(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            // The round is still STARTING here, so the running-state helper would reject every player.
            // 此时对局仍处于 STARTING，运行态判定会拒绝所有玩家。
            if (receivesRoundStartWand(game.hasAnyRole(player), game.isPlayerDead(player.getUuid()),
                    game.getRole(player))) {
                grantIfMissing(player);
            }
        }
    }

    /** Only a living final Magic Apprentice with a role. / 只有拥有身份且存活的最终魔法学徒。 */
    static boolean receivesRoundStartWand(boolean hasRole, boolean dead, @Nullable Role finalRole) {
        return hasRole && !dead && MagicApprenticeRules.isMagicApprentice(finalRole);
    }

    /**
     * Mid-round entry: a playing, living player who becomes a Magic Apprentice while the round is ACTIVE. Round-start
     * assignments (STARTING) wait for the final-role phase.
     * 中途入口：在 ACTIVE 对局中成为魔法学徒、参与且存活的玩家。开局分配（STARTING）等待最终身份阶段。
     */
    static void grantLateWand(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)) {
            grantIfMissing(player);
        }
    }

    private static void grantIfMissing(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        if (inventory.contains(ApprenticeWands::isWand)) {
            return;
        }
        // A fresh wand reads as ApprenticeWandState.INITIAL (full mana, the Fireball only). Shown slot first (hotbar,
        // then the limited inventory's second row), so it is in reach.
        // 新法杖读作 ApprenticeWandState.INITIAL（满魔力，只有火球术）。优先放入显示栏位（快捷栏，再受限物品栏第二行），保证拿得到。
        ItemStack wand = new ItemStack(SparkDlcItems.apprenticeWand());
        if (!LimitedInventoryDelivery.insertInShownSlot(player, wand)) {
            inventory.insertStack(wand);
        }
        inventory.markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }
}
