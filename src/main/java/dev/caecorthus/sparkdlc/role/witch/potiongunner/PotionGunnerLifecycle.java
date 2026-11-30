package dev.caecorthus.sparkdlc.role.witch.potiongunner;

import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionShellEntity;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.caecorthus.sparkdlc.util.StaggeredSweep;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;

/**
 * Bound-item lifecycle. The launcher and shells are bound to their holder's life, never to the role (owner
 * 2026-11-30, the USEC rule): they are stripped on terminal death, reset and finalize, and by the staggered sweep from
 * a participant who is not alive; no role change and no sweep takes them from a living holder who is not a Potion
 * Gunner, and whoever holds them can use them. The same sweep re-grants a launcher to a living gunner who has none
 * (covering any inventory rewrite) and reconciles that gunner's copies only. The sweep binds only match participants
 * ({@link OffMatchUse#isMatchParticipant}, owner rule 2026-10-04): a free holder's copies are never stripped, granted,
 * deduplicated or surfaced. Match shells still in flight are discarded by the shell entity itself once the round
 * stops; finalize discards every shell. Because the sweep re-grants, a bound item must never be handed to a world
 * target that keeps it (the entity-use veto here, the decorated-pot mixin). Also registers the fire replay formatter.
 * 绑定物品生命周期。炮筒与炮弹只绑定持有者的生命，从不绑定职业（所有者 2026-11-30，USEC 规则）：最终死亡、重置、收尾时
 * 收走，错峰清扫也会从未存活的参与者身上收走；换职业与清扫都不会从不是药炮手的存活持有者身上收走，谁持有谁就能用。同一次
 * 清扫也会给没有炮筒的存活药炮手补发（覆盖任何对背包的重写），且只校正该药炮手自己的物品。清扫只约束对局参与者
 * （{@link OffMatchUse#isMatchParticipant}，所有者规则 2026-10-04）：自由持有者的物品从不被收走、补发、去重或移出。
 * 仍在飞行的对局炮弹在对局停止后由炮弹实体自行移除；收尾清理移除所有炮弹。由于清扫会补发，绑定物品绝不能交给会留下它的
 * 世界目标（此处的实体交互否决与饰纹陶罐 mixin）。同时注册发射回放格式化器。
 */
public final class PotionGunnerLifecycle {
    /** Cadence of the staggered bound-item sweep. / 绑定物品错峰清扫的间隔。 */
    static final int SWEEP_INTERVAL_TICKS = 20;

    private static boolean registered;

    private PotionGunnerLifecycle() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PotionGunnerReplay.register();
        // No RoleAssigned listener here (owner 2026-11-30): a role change away from the gunner strips nothing, the
        // former gunner keeps the launcher and shells. Granting a new gunner is the feature service's listener.
        // 这里没有 RoleAssigned 监听器（所有者 2026-11-30）：换成其他职业时不收走任何东西，前药炮手保留炮筒与炮弹。
        // 给新药炮手发放由功能服务的监听器负责。
        // A trait-intercepted death (Last Stand) leaves the player in play, so nothing is stripped.
        // 被词条拦截的死亡（最后的坚守）使玩家仍留在对局中，因此不收走任何物品。
        KillPlayer.AFTER.register((victim, killer, deathReason) -> {
            if (SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
                return;
            }
            PotionGunnerLoadoutService.stripAll(victim);
        });
        // The launcher and shells cannot be handed to item frames, armor stands or allays. Both sides: the client stops
        // before sending, the server refuses a forged packet. Decorated pots are handled by
        // mixin/potiongunner/DecoratedPotBlockPotionGunnerItemMixin instead, so the launcher's own use still runs
        // there.
        // 炮筒与炮弹无法交给物品展示框、盔甲架或悦灵。双端生效：客户端在发包前拦截，服务端拒绝伪造的数据包。
        // 饰纹陶罐改由 DecoratedPotBlockPotionGunnerItemMixin 处理，因此在陶罐前炮筒自身的使用照常进行。
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
                PotionGunnerInventoryRules.blocksEntityUse(player.getStackInHand(hand), entity)
                        ? ActionResult.FAIL : ActionResult.PASS);
        ResetPlayer.EVENT.register(PotionGunnerLoadoutService::stripAll);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (!(world instanceof ServerWorld serverWorld)) {
                return;
            }
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                PotionGunnerLoadoutService.stripAll(player);
            }
            // Shells still in flight never outlive the round. / 仍在飞行的炮弹不会延续到对局之外。
            PotionShellEntity.discardAll(serverWorld);
        });
        ServerTickEvents.END_WORLD_TICK.register(PotionGunnerLifecycle::sweep);
    }

    /** Each player is visited once per interval, offset by entity id. / 每名玩家每个间隔按实体 id 错开访问一次。 */
    static boolean isSweepTick(long worldTime, int entityId) {
        return StaggeredSweep.isDue(worldTime, entityId, SWEEP_INTERVAL_TICKS);
    }

    /**
     * What one sweep does to a match participant. ENSURE_LAUNCHER reconciles the gunner's kit
     * ({@link PotionGunnerLoadoutService#ensureLauncher}); LEAVE touches nothing (no strip, no grant, no dedupe, no
     * surfacing); STRIP removes every launcher and shell.
     * 一次清扫对一名对局参与者的处理。ENSURE_LAUNCHER 校正药炮手的装备（{@link PotionGunnerLoadoutService#ensureLauncher}）；
     * LEAVE 完全不动（不收走、不补发、不去重、不移出）；STRIP 移除所有炮筒与炮弹。
     */
    enum SweepAction {
        ENSURE_LAUNCHER,
        LEAVE,
        STRIP
    }

    /**
     * The sweep's action for a match participant (owner 2026-11-30: bound to the holder's life, never to the role). A
     * participant who is not playing and alive (dead, a Wraith) is stripped, whatever the role. A living Potion Gunner
     * keeps exactly one launcher. Any other living participant who holds a launcher or shells (a role change away from
     * the gunner, a looted or given copy) is left alone. Spectator mode is not read, so a gunner swallowed by the
     * NoellesRoles Taotie keeps the launcher and shells (Time Stealer rule).
     * 清扫对一名对局参与者的处理（所有者 2026-11-30：只绑定持有者的生命，从不绑定职业）。不在局或已死亡的参与者（死者、冤魂）
     * 无论职业都会被收走。存活的药炮手保持恰好一个炮筒。其他持有炮筒或炮弹的存活参与者（从药炮手换成别的职业、捡到或被给予的
     * 物品）完全不动。不读取旁观模式，因此被 NoellesRoles 饕餮吞下的药炮手保留炮筒与炮弹（与窃时者规则一致）。
     */
    static SweepAction sweepAction(boolean playingAndAlive, boolean potionGunner) {
        if (!playingAndAlive) {
            return SweepAction.STRIP;
        }
        return potionGunner ? SweepAction.ENSURE_LAUNCHER : SweepAction.LEAVE;
    }

    private static void sweep(ServerWorld world) {
        long time = world.getTime();
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!isSweepTick(time, player.getId()) || !OffMatchUse.isMatchParticipant(player)) {
                continue;
            }
            switch (sweepAction(GameFunctions.isPlayerPlayingAndAlive(player),
                    PotionGunnerRules.isPotionGunner(GameWorldComponent.KEY.get(world).getRole(player)))) {
                case ENSURE_LAUNCHER -> PotionGunnerLoadoutService.ensureLauncher(player);
                case STRIP -> PotionGunnerLoadoutService.stripAll(player);
                case LEAVE -> {
                }
            }
        }
    }
}
