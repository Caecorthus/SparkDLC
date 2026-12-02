package dev.caecorthus.sparkdlc.role.killer.blackraven;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseBootstrap;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseService;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;

/** Registers Black Raven lifecycle hooks while keeping the global event owner declarative. */
public final class BlackRavenFeatureService {
    /**
     * Wathe's ON_FINISH_INITIALIZE phase for the Black Raven, ordered after the default phase so Wathe has started
     * the replay match (the binding id) and every default listener (e.g. the trait compensation) has settled final
     * roles, whatever the mod initializer order.
     * 黑羽鸦在 Wathe ON_FINISH_INITIALIZE 上使用的阶段，排在默认阶段之后：无论模组初始化顺序如何，此时 Wathe
     * 已开始回放对局（绑定 id），所有默认监听器（如词条补偿）也已确定最终身份。
     */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("black_raven_finish_initialize");

    private static boolean registered;

    private BlackRavenFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        FeatherBladeMeleeService.register();
        BlackRavenDisguiseBootstrap.register();
        BlackRavenEconomyService.register();
        RoleAssigned.EVENT.register((player, role) -> {
            if (!(player instanceof ServerPlayerEntity serverPlayer)) {
                return;
            }
            BlackRavenPerceptionPlayerComponent perception = BlackRavenPerceptionPlayerComponent.KEY.get(serverPlayer);
            if (!BlackRavenRules.isBlackRaven(role)) {
                // Role loss ends any disguise first: stashes vanish, the live set stays with the new role.
                // 失去职业时先结束伪装：存档消失，当前物品留给新职业。
                BlackRavenDisguiseService.endForRoleLoss(serverPlayer);
                // Owner 2026-12-01: the ledger and the mask are never taken for a role, so no role change strips them
                // and the pages already written (the perceived players) stay with the holder. Only the running
                // Perception window, the role's skill, ends; the Feather Blade is still taken here.
                // 所有者 2026-12-01：感知册与假面从不因职业被收走，因此换职业不收走它们，已写下的册页（已感知的玩家）
                // 也留给持有者。只结束进行中的感知窗口（职业的技能）；羽刃仍在此处收走。
                if (perception.hasRoundState()) {
                    BlackRavenPerceptionService.endForRoleLoss(serverPlayer);
                    BlackRavenLoadoutService.removeFeatherBlades(serverPlayer);
                }
                return;
            }
            // A re-assigned, still disguised Raven reverts first so the kit re-grant cannot duplicate stashed items.
            // 被重新指定且仍在伪装的黑羽鸦先恢复原身份，避免重新发放套装时与存档物品重复。
            BlackRavenDisguiseService.revertForRoleReassign(serverPlayer);
            BlackRavenLoadoutService.assignForRole(serverPlayer, role);
        });
        KillPlayer.AFTER.register((victim, killer, deathReason) -> clearDeadPlayer(victim));
        // The bound ledger and mask cannot be handed to item frames, armor stands or allays. Both sides: the client
        // stops before sending, the server refuses a forged packet. Decorated pots are handled by
        // mixin/blackraven/DecoratedPotBlockBlackRavenItemMixin instead, so the ledger and mask still open there.
        // 绑定的账本与假面无法交给物品展示框、盔甲架或悦灵。双端生效：客户端在发包前拦截，服务端拒绝伪造的数据包。
        // 饰纹陶罐改由 DecoratedPotBlockBlackRavenItemMixin 处理，因此对着陶罐时账本与假面仍可打开。
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
                BlackRavenInventoryRules.blocksEntityUse(player.getStackInHand(hand), entity)
                        ? ActionResult.FAIL : ActionResult.PASS);
        ResetPlayer.EVENT.register(player -> {
            BlackRavenDisguiseService.clearForReset(player);
            clearRoundItems(player);
        });
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (!(world instanceof ServerWorld serverWorld)) {
                return;
            }
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                BlackRavenMarkPlayerComponent.KEY.get(player).clear();
                if (BlackRavenRules.isBlackRaven(game.getRole(player))) {
                    bindRaven(player, serverWorld, game);
                } else {
                    BlackRavenDisguiseService.clearForReset(player);
                    BlackRavenPerceptionPlayerComponent.KEY.get(player).clear();
                }
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (!(world instanceof ServerWorld serverWorld)) {
                return;
            }
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                BlackRavenDisguiseService.clearForReset(player);
                if (BlackRavenPerceptionPlayerComponent.KEY.get(player).hasRoundState()) {
                    BlackRavenPerceptionService.clearForRoleLossOrDeath(player);
                }
                BlackRavenMarkPlayerComponent.KEY.get(player).clear();
                BlackRavenLoadoutService.removeOwnedItems(player);
                BlackRavenLoadoutService.removeFeatherBlades(player);
            }
        });
        ServerDisconnectCleanup.register((player, server) -> {
            if (BlackRavenPerceptionPlayerComponent.KEY.get(player).isActive()) {
                BlackRavenPerceptionService.cancelForDisconnect(player);
            }
            BlackRavenDisguiseService.onDisconnect(player);
        });
    }

    /**
     * Death cleanup. The disguise ends first (every stash vanishes; the live set already went through Wathe's
     * drop loop), then the Perception cleanup and owned-item removal, which also removes the Raven Mask.
     * 死亡清理：先结束伪装（所有存档消失；当前物品已经过 Wathe 掉落流程），再执行感知清理与自有物品移除（含鸦羽假面）。
     */
    private static void clearDeadPlayer(ServerPlayerEntity player) {
        BlackRavenDisguiseService.endForDeath(player);
        clearRoundItems(player);
    }

    private static void clearRoundItems(ServerPlayerEntity player) {
        if (BlackRavenPerceptionPlayerComponent.KEY.get(player).hasRoundState()) {
            BlackRavenPerceptionService.clearForRoleLossOrDeath(player);
        }
        BlackRavenMarkPlayerComponent.KEY.get(player).clear();
        // The Feather Blade ends with its holder's life and with the round, whatever the holder's role.
        // 羽刃随持有者的生命与对局一同终结，与持有者的职业无关。
        BlackRavenLoadoutService.removeFeatherBlades(player);
        if (BlackRavenRules.isBlackRaven(GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player))) {
            BlackRavenLoadoutService.removeOwnedItems(player);
        } else {
            BlackRavenLoadoutService.removeLedger(player);
        }
    }

    /**
     * Mid-round entry for a player who becomes a Black Raven after the round start (Schrödinger's Cat
     * transformation): the same per-player match binding, Tab B snapshot and ledger check the round start hands out,
     * called once after {@code RoleAssigned}.
     * 对局开始后才成为黑羽鸦的玩家的中途入口（薛定谔之猫转化）：
     * 与开局相同的个人对局绑定、B 栏名单快照与账本检查，在 {@code RoleAssigned} 之后调用一次。
     */
    public static void beginLateRound(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (BlackRavenRules.isBlackRaven(game.getRole(player))) {
            bindRaven(player, world, game);
        }
    }

    /**
     * Binds the disguise state and snapshots Tab B before the kit check; the one binding path shared by the round start
     * and {@link #beginLateRound}. / 在检查装备前绑定伪装状态并快照名单；开局与 {@link #beginLateRound} 共用的唯一绑定路径。
     */
    private static void bindRaven(ServerPlayerEntity player, ServerWorld world, GameWorldComponent game) {
        BlackRavenDisguiseService.beginRound(player, world, game);
        BlackRavenPerceptionService.bindCurrentMatch(player);
        BlackRavenLoadoutService.restoreLedgerIfNeeded(player);
    }
}
