package dev.caecorthus.sparkdlc.tablet;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.attendant.AttendantRules;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;

import java.util.EnumSet;
import java.util.List;

/**
 * Grants the tablet; it is never sold and takes no shop slot (the class name is historical). Every
 * tablet-eligible player ({@link TabletShopRules#isTabletEligible}) gets one free at round start, and a reconciliation
 * pass covers players who become eligible mid-round. At most one grant per player per round.
 * 发放平板；平板从不出售，也不占用商店栏位（类名沿用旧称）。每名符合条件的玩家开局免费获得一台，
 * 局中才获得资格的玩家由对账轮次补发。每名玩家每局最多发放一次。
 */
public final class TabletShopService {
    private static boolean registered;

    private TabletShopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Corrupt Cop joins the faction core's PoliceRoles: the police network (TabletShopRules#isPoliceNetworkRole).
        // 黑警注册进阵营核心的 PoliceRoles，即加入义警平板网络。
        TabletShopRules.registerCorruptCopPoliceRole();
    }

    /**
     * Round-start grant from {@code GameEvents.ON_FINISH_INITIALIZE}: runs after every RoleAssigned of Wathe's
     * initializeGame (including the Conscience trait's compensation, which may rewrite a role), so it sees final roles
     * and traits, before the round becomes ACTIVE. Must run after the tablet round state is cleared.
     * 开局发放（ON_FINISH_INITIALIZE）：在 Wathe initializeGame 的所有 RoleAssigned（含可能改写身份的
     * 良心天赋补偿）之后、对局变为 ACTIVE 之前执行，因此看到的是最终身份与天赋。必须在清理平板本局状态之后调用。
     */
    public static void grantStarterTablets(ServerWorld world, GameWorldComponent game) {
        TabletWorldComponent state = TabletWorldComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            // Status is still STARTING here, so isPlayerPlayingAndAlive would be false for everyone.
            // 此时状态仍为 STARTING，isPlayerPlayingAndAlive 对所有人都为 false。
            if (game.hasAnyRole(player)) {
                settle(player, state, false);
            }
        }
    }

    /**
     * Mid-round reconciliation (END_WORLD_TICK, every {@link TabletShopRules#GRANT_RECONCILE_INTERVAL_TICKS} while
     * ACTIVE) instead of a RoleAssigned-time grant: Grand Witch recruitment fires RoleAssigned and then
     * rewrites every inventory slot from a snapshot (wiping anything given inside the event), and Wraith promotion uses
     * addRole without firing RoleAssigned at all. Each alive, eligible, not-yet-settled player gets a tablet only if
     * they hold none, and is settled either way; a missing tablet never re-triggers a grant, because the Black Raven
     * disguise stashes inventory items and a re-grant would duplicate when the stash returns. Since every round role is
     * settled at the start, an already-settled player who gains a network or feature mid-round gets only the new lines.
     * 局中对账（ACTIVE 期间于 END_WORLD_TICK 每隔固定 tick 执行），取代 RoleAssigned 时发放：大魔女招募会先触发
     * RoleAssigned、再按快照重写所有物品栏槽位（事件内发放的物品会被抹掉）；冤魂晋升使用 addRole，根本不触发 RoleAssigned。
     * 每名存活、有资格且尚未结算的玩家只在身上没有平板时获得一台，无论是否发放都记为已结算；平板缺失绝不会再次触发发放，
     * 因为黑羽鸦伪装会暂存物品，重复发放会在暂存归还时产生第二台。由于每个局内身份开局即已结算，局中获得新网络或功能的已结算玩家
     * 只会收到新增的提示。
     */
    public static void tick(ServerWorld world) {
        if (world.getTime() % TabletShopRules.GRANT_RECONCILE_INTERVAL_TICKS != 0) {
            return;
        }
        if (GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        TabletWorldComponent state = TabletWorldComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (GameFunctions.isPlayerPlayingAndAlive(player)) {
                settle(player, state, true);
            }
        }
    }

    private static void settle(ServerPlayerEntity player, TabletWorldComponent state, boolean syncAfterGrant) {
        // Same identity facts as channel membership (TabletChannelResolver.identityChannels), plus the real Attendant
        // and the real Bomber. / 与频道成员资格相同的身份事实（identityChannels），再加真实乘务员与真实炸弹客身份。
        TabletChannelRules.Facts facts = TabletChannelResolver.facts(player);
        EnumSet<TabletChannel> channels = TabletChannelRules.allowed(facts);
        boolean realAttendant = isRealAttendant(player);
        // Real round role only: a Coroner's Bomber disguise gets no drones, so no drone tablet either.
        // 只看真实局内身份：验尸官的炸弹客伪装没有无人机，因此也不发无人机平板。
        boolean realBomber = DroneService.isRealBomber(player);
        if (!TabletShopRules.isTabletEligible(facts.hasRole(), !channels.isEmpty(), realAttendant, realBomber)) {
            // Not settled: a later role/trait/faction change can still make this player eligible this round.
            // 不记为已结算：本局之后的身份/天赋/阵营变化仍可能让该玩家获得资格。
            return;
        }
        // The Conductor is eligible through the public channel like every round role; only her line is added here.
        // 列车长与所有局内身份一样经公共频道获得资格；这里只多发她的那一行提示。
        List<String> keys = TabletShopRules.grantMessageKeys(channels, facts.undercover(), realAttendant, realBomber,
                isRealConductor(player));
        if (state.isTabletGrantSettled(player.getUuid())) {
            // Every round role holds a tablet from the start, so a mid-round change (a Wraith promoted to killer, a
            // recruited Accomplice, a new real Bomber) only explains the networks/features it just gained.
            // 每个局内身份开局就持有平板，因此局中变化（冤魂晋升为杀手、被招募的共犯、新的真实炸弹客）只解释新获得的网络或功能。
            for (String key : state.markGrantLinesShown(player.getUuid(), keys)) {
                player.sendMessage(Text.translatable(key), false);
            }
            return;
        }
        if (!hasTabletAnywhere(player)) {
            if (!player.giveItemStack(new ItemStack(SparkDlcItems.tablet()))) {
                // Full inventory: stay unsettled so the next reconciliation pass retries.
                // 物品栏已满：保持未结算，由下一轮对账重试。
                return;
            }
            for (String key : keys) {
                player.sendMessage(Text.translatable(key), false);
            }
            if (syncAfterGrant) {
                TabletStateService.syncTo(player);
            }
        }
        // A player who already held one got no lines; later changes still explain only what is new.
        // 本就持有平板的玩家不发提示；之后的变化仍只解释新增部分。
        state.markGrantLinesShown(player.getUuid(), keys);
        state.markTabletGrantSettled(player.getUuid());
    }

    private static boolean isRealAttendant(PlayerEntity player) {
        // Real round role only: a Coroner's Attendant disguise is lent a temporary tablet by CoronerService instead.
        // 只看真实局内身份：验尸官的乘务员伪装改由 CoronerService 借出临时平板。
        return AttendantRules.isAttendant(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    private static boolean isRealConductor(PlayerEntity player) {
        // Real round role only, like the Attendant's line. / 只看真实局内身份，与乘务员的提示相同。
        return NoellesRoleIds.isConductor(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    private static boolean hasTabletAnywhere(ServerPlayerEntity player) {
        // Every slot plus the cursor stack (the inventory screen may be open), so a grant never duplicates a tablet.
        // 扫描所有槽位以及鼠标上的物品（物品栏界面可能打开），保证发放绝不重复。
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(SparkDlcItems.tablet())) {
                return true;
            }
        }
        return player.currentScreenHandler != null
                && player.currentScreenHandler.getCursorStack().isOf(SparkDlcItems.tablet());
    }
}
