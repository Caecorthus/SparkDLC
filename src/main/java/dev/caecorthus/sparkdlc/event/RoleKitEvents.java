package dev.caecorthus.sparkdlc.event;

import dev.caecorthus.sparkdlc.cooldown.provider.AdminClearedItemLocks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.faction.api.DenyActionPolicy;
import dev.caecorthus.sparkdlc.collision.PlayerCollisionGraceWorldComponent;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphBodyDisguiseWorldComponent;
import dev.caecorthus.sparkdlc.item.m67.M67RoundService;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverService;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditShopService;
import dev.caecorthus.sparkdlc.role.civilian.noisemaker.NoisemakerGlowService;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomBackpackService;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomInvisibilitySpeedService;
import dev.caecorthus.sparkdlc.role.civilian.attendant.AttendantFlashlightService;
import dev.caecorthus.sparkdlc.role.civilian.attendant.DoorLogService;
import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderVodkaStaminaService;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardProtectionService;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardShieldService;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardShopService;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneCombatService;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DronePilotService;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneService;
import dev.caecorthus.sparkdlc.role.killer.bomber.BomberTrapService;
import dev.caecorthus.sparkdlc.role.killer.bomber.TimedBombService;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerEngineerService;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerShopService;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopAbilityService;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCaseService;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterPistolService;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterSniffService;
import dev.caecorthus.sparkdlc.economy.RoleEconomyService;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerCaptureDeviceService;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerSabotageRepairService;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerShopService;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunGuards;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphlingService;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphlingShopService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalSelfBuzz;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyBalloonService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyBalloonShopService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerSkillService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerTaotieService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponHits;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.spiritualist.SpiritPossessionService;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadFeatureService;
import dev.caecorthus.sparkdlc.role.killer.poisoner.PoisonerEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumShopService;
import dev.caecorthus.sparkdlc.role.civilian.recaller.RecallerEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.recaller.RecallerShopService;
import dev.caecorthus.sparkdlc.role.civilian.reporter.ReporterCommunicationManager;
import dev.caecorthus.sparkdlc.role.civilian.toxicologist.ToxicologistAntidoteService;
import dev.caecorthus.sparkdlc.role.civilian.toxicologist.ToxicologistBluePassiveService;
import dev.caecorthus.sparkdlc.role.civilian.toxicologist.ToxicologistBlueVitriolService;
import dev.caecorthus.sparkdlc.role.civilian.toxicologist.ToxicologistCapsuleShop;
import dev.caecorthus.sparkdlc.role.civilian.attendant.FlashlightBlackoutService;
import dev.caecorthus.sparkdlc.role.civilian.undercover.DoorBreachService;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoles;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverService;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverShopService;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverTomahawkService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranBlackoutService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranShopService;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureFeatureService;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSkateboardService;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSuperCurseService;
import dev.caecorthus.sparkdlc.role.neutral.shadowjester.ShadowJesterShowdownService;
import dev.caecorthus.sparkdlc.role.civilian.waiter.WaiterTaskRevealService;
import dev.caecorthus.sparkdlc.role.civilian.timekeeper.TimekeeperWatchService;
import dev.caecorthus.sparkdlc.role.civilian.timekeeper.TimekeeperWatchComponent;
import dev.caecorthus.sparkdlc.entity.RealityAnchorAuraService;
import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.sabotage.BlackoutSightService;
import dev.caecorthus.sparkdlc.sabotage.ImpostorLockpickService;
import dev.caecorthus.sparkdlc.sabotage.SabotageService;
import dev.caecorthus.sparkdlc.tablet.TabletShopService;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialKillerCooldownService;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolGuardService;

/**
 * Registers server events for role kits before the mod's own role listeners in {@link RoleEvents}.
 * 统一注册职业套件的服务端事件，先于 {@link RoleEvents} 中的自有职业监听器。
 */
public final class RoleKitEvents {
    private RoleKitEvents() {
    }

    public static void register() {
        registerKitServices();
        registerWorldTickServices();

        RoleAssigned.EVENT.register(RoleKitEvents::onRoleAssigned);
        // Per-player round reset (round start, round end, lobby); PlayerRoundReset lists where Wathe fires it.
        // 单人回合重置（开局、终局、大厅）；Wathe 的触发位置见 PlayerRoundReset。
        ResetPlayer.EVENT.register(PlayerRoundReset::reset);
        KillPlayer.AFTER.register(RoleKitEvents::afterKill);

        GameEvents.ON_FINISH_FINALIZE.register(RoleKitEvents::onRoundFinalized);
        ServerRoundStart.registerDefault(RoleKitEvents::onRoundInitialized);

        // The Detective's bow and poison arrows (PR #21): role grant, death / reset / round-end cleanup. Appended last
        // so every existing listener keeps its order. / 侦探的弓与毒箭（PR #21）：职业发放，以及死亡、重置、回合结束清理。
        // 追加在最后，所有既有监听器的顺序不变。
        dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat.register();
        // The Conductor's door control (owner 2026-12-09): request, cooldown lifecycle and the door lock. Appended
        // last, so every existing listener keeps its order; the lock sits in its own phase ahead of the default one.
        // 列车长的车门控制（所有者 2026-12-09）：请求、冷却生命周期与门锁。追加在最后，所有既有监听器的顺序不变；门锁位于自己的
        // 阶段，排在默认阶段之前。
        dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorDoorControlService.register();
    }

    private static void registerKitServices() {
        // Admin /sparkdlc clearCooldown also releases the item locks that the features below re-sync every tick
        // (drones, the M67 opening, the skateboard, the democracy shield, the sabotage tablet).
        // 管理员 /sparkdlc clearCooldown 同时释放下列功能每刻重新同步的物品锁（无人机、M67 开局锁、滑板、民主盾牌、破坏平板）。
        AdminClearedItemLocks.register();
        M67RoundService.initialize();
        DroneService.register();
        BomberTrapService.register();
        TimedBombService.register();
        DroneCombatService.register();
        DronePilotService.register();
        CorruptCopFeatureService.register();
        CorruptCopAbilityService.register();
        CoronerEngineerService.register();
        CoronerService.register();
        CoronerShopService.register();
        DetectiveCaseService.register();
        DoorLogService.register();
        FlashlightBlackoutService.register();
        VeteranBlackoutService.register();
        RoleEconomyService.register();
        KillerTeamEconomyService.register();
        EngineerSabotageRepairService.register();
        EngineerShopService.register();
        // Server-side interaction lock of the capture stun (also runs on the client). / 捕捉定身的服务端交互锁（客户端同样运行）。
        EngineerStunGuards.register();
        MorphlingService.register();
        MorphlingShopService.register();
        // Party Animal: the Party Balloon (25), right after Wathe's firecracker. / 派对狂：派对气球（25），紧跟在鞭炮之后。
        PartyBalloonShopService.register();
        PathogenFeatureService.register();
        TaotieHeadFeatureService.register();
        // Spiritualist Wraith possession: opening cooldown, round cleanup and the far-view tick.
        // 灵界行者附身冤魂：开局冷却、单局清理与远距离视野的每刻处理。
        SpiritPossessionService.register();
        PoisonerEconomyService.register();
        ProfessorSerumShopService.register();
        ReporterCommunicationManager.register();
        RecallerShopService.register();
        ToxicologistAntidoteService.register();
        ToxicologistBluePassiveService.register();
        ToxicologistCapsuleShop.register();
        ToxicologistBlueVitriolService.register();
        TabletShopService.register();
        TabletStateService.register();
        SabotageService.register();
        // Reworked Undercover (2026-10-19): shop (CQCM mask), stage 2, blackout look; immune to the Bell Ringer's
        // echo like before, now that it gets fake tasks.
        // 重做后的卧底（2026-10-19）：商店（CQCM 面具）、第二阶段、熄灯形态；有了假任务后仍和以前一样不受敲钟人回响影响。
        UndercoverShopService.register();
        UndercoverTomahawkService.register();
        DoorBreachService.register();
        ServerTickEvents.END_WORLD_TICK.register(UndercoverService::tick);
        SparkFactionApi.registerPlayerAffectPolicy(
                new DenyActionPolicy(UndercoverService.BELL_ECHO_ACTION, UndercoverRoles::isUndercover));
        VeteranShopService.register();
        VultureSkateboardService.register();
        // Super Curse death scream / curse stop on KillPlayer.AFTER and round end; registered after the skateboard.
        // 超级骂的死亡惨叫与停止逻辑挂在 KillPlayer.AFTER 与回合结束上；注册在滑板之后。
        VultureSuperCurseService.register();
        // Vulture rework (owner 2026-12-13): eat channel, coin bonus, shop, Standard Revolver.
        // 秃鹫重做（所有者 2026-12-13）：进食引导、金币奖励、商店、制式左轮。
        VultureFeatureService.register();
        // Party Animal's Partygoer: task unlock, lifecycle, rage on KillPlayer.AFTER and round-end cleanup.
        // 派对狂的派对客：任务解锁、生命周期、KillPlayer.AFTER 上的狂怒与对局结束清理。
        PartygoerSkillService.register();
        PartygoerService.register();
        // Party Animal's self voice change confirm: drops a pending prompt on death, disconnect, role change, round end.
        // 派对狂对自己变声的确认：死亡、掉线、职业变更、对局结束时清除待确认请求。
        PartyAnimalSelfBuzz.register();
        // Wathe bat on a Partygoer (left-click callback in the drone weapon phase); every other weapon hooks in place.
        // Wathe 球棒打派对客（无人机武器阶段的左键回调）；其余武器各自就地挂钩。
        PartygoerWeaponHits.register();
        // Taotie swallowing a Partygoer: the 5 s kick-to-death countdown and early release on death, disconnect, round end.
        // 饕餮吞派对客：5 秒踢死倒计时，以及死亡、掉线、对局结束时提前放出。
        PartygoerTaotieService.register();
        // The Veteran snapshots factions before death and settles coins afterwards.
        // 老兵经济服务同时注册死亡前阵营快照和死亡后金币结算。
        VeteranEconomyService.register();
        ShadowJesterShowdownService.register();
        // Completing a task gives the Waiter a private 30-second reveal.
        // 任务完成后记录 30 秒的服务员专属透视状态。
        WaiterTaskRevealService.register();
        TimekeeperWatchService.register();
        SerialKillerCooldownService.register();
        // Bodyguard: vest and shield shop, target death penalty, no shooter penalty for a blocked revolver shot.
        // 保镖：商店（防弹衣/民主盾牌）、目标死亡罚款、盾挡下的左轮不惩罚射手。
        BodyguardShopService.register();
        BodyguardEconomyService.register();
        BodyguardProtectionService.register();
        // Serial pistols: the sweep of a holder who is not playing and alive, and the world-use guard.
        // 连环手枪：对不在对局中或已死亡的持有者的清扫，以及世界交互防护。
        SerialPistolGuardService.register();
        // Bandit moddable revolver: shop (late phase, after NoellesRoles' Bandit handler) and round seating/reconcile.
        // 强盗改装左轮：商店（晚于 NoellesRoles 强盗处理器的阶段）与子弹到位/对账。
        BanditShopService.register();
        // Reality stabilization anchor: night vision upkeep and the round-end sweep, then the left-click that breaks
        // one (default attack phase; it answers for anchors only).
        // 现实稳定锚：夜视维护与回合结束清理，然后是打掉锚的左键回调（默认攻击阶段；只对锚作答）。
        RealityAnchorAuraService.register();
        RealityAnchorHits.register();
    }

    private static void registerWorldTickServices() {
        ServerTickEvents.END_WORLD_TICK.register(BanditRevolverService::tick);
        ServerTickEvents.END_WORLD_TICK.register(CoronerEconomyService::tick);
        ServerTickEvents.END_WORLD_TICK.register(CoronerService::tick);
        // The Recaller's passive income is paid on the world clock at the end of the server world tick.
        // 回溯者被动收入需要按世界 tick 定时结算，注册在服务端世界 tick 末尾。
        ServerTickEvents.END_WORLD_TICK.register(RecallerEconomyService::tick);
        ServerTickEvents.END_WORLD_TICK.register(TabletStateService::tick);
        // Mid-round tablet grant reconciliation (replaces a RoleAssigned-time grant; see TabletShopService#tick).
        // 局中平板补发对账（取代 RoleAssigned 时发放；见 TabletShopService#tick）。
        ServerTickEvents.END_WORLD_TICK.register(TabletShopService::tick);
        // Must stay on END_WORLD_TICK: it reads what the trait player component tick did earlier in this world tick.
        // 必须挂在 END_WORLD_TICK：它读取同一世界 tick 内词条玩家组件刚做的结果。
        ServerTickEvents.END_WORLD_TICK.register(ToxicologistBluePassiveService::tick);
        ServerTickEvents.END_WORLD_TICK.register(VeteranBlackoutService::tick);
        BlackoutSightService.register();
        ServerTickEvents.END_WORLD_TICK.register(BlackoutSightService::tick);
        // After packet handling in the same tick: sees hotbar switches and raises opened this tick.
        // 位于同一 tick 的数据包处理之后：能看到本 tick 的快捷栏切换与举盾。
        ServerTickEvents.END_WORLD_TICK.register(BodyguardShieldService::tick);
        // Vodka's stamina cap must not outlive its Stimulation effect (T-0058); see BartenderVodkaStaminaService.
        // 伏特加的体力上限不能比亢奋效果活得更久（T-0058）；见 BartenderVodkaStaminaService。
        ServerTickEvents.END_WORLD_TICK.register(BartenderVodkaStaminaService::tick);
        // An invisible Phantom runs with Speed III (owner, 2026-12-04).
        // 隐身的幽灵获得速度 III（所有者，2026-12-04）。
        PhantomInvisibilitySpeedService.register();
    }

    private static void onRoleAssigned(PlayerEntity player, @Nullable Role role) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            CorruptCopAbilityService.reset(serverPlayer);
            CoronerService.assignForRole(serverPlayer, role);
            RoleEconomyService.assignForRole(serverPlayer, role);
            UndercoverService.assignForRole(serverPlayer);
            AttendantFlashlightService.assignForRole(serverPlayer, role);
            DetectiveCaseService.assignForRole(serverPlayer, role);
            DemonHunterSniffService.assignForRole(serverPlayer, role);
            // Only the initial grant depends on assignment; changing roles preserves the pistol and its ammunition.
            // 赋职只负责发放初始空枪，转职保留原枪和余弹。
            DemonHunterPistolService.assignForRole(serverPlayer, role);
            VultureSuperCurseService.assignForRole(serverPlayer, role);
            PartygoerSkillService.assignForRole(serverPlayer, role);
            MorphlingService.assignForRole(serverPlayer, role);
            PhantomBackpackService.clearPlayer(serverPlayer);
            ToxicologistAntidoteService.clearPlayer(serverPlayer);
            VeteranKnifeService.assignForRole(serverPlayer, role);
            BodyguardShieldService.resetRound(serverPlayer);
            if (role == org.agmas.noellesroles.Noellesroles.TIMEKEEPER) {
                TimekeeperWatchComponent.KEY.get(serverPlayer).reset();
                serverPlayer.giveItemStack(dev.caecorthus.sparkdlc.SparkDlcItems.dyingWatch().getDefaultStack());
            }
        }
    }

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
            Identifier deathReason) {
        // The Noisemaker's 15-second killer glow is passive and stays out of the replay.
        // 大嗓门死亡后的“杀手发光 15 秒”是被动效果，不写入回放。
        NoisemakerGlowService.glowKillerWhenNoisemakerDies(victim, killer, deathReason);
        CoronerService.afterKill(victim);
        MorphlingService.afterKill(victim, killer, deathReason);
        ToxicologistBluePassiveService.clearPlayer(victim);
        // The vest and shield die with whoever holds them: nothing to loot or keep. / 防弹衣与盾随持有者死亡消失，无从拾取或保留。
        BodyguardShieldService.clearGear(victim, true);
        UndercoverService.afterDeath(victim);
        PartyBalloonService.clearPlayer(victim);
        // A dead holder loses the Bandit gear; a dead Bandit also leaves a plain revolver behind. / 死亡的持有者失去强盗装备；强盗死亡时另留下一把普通左轮。
        BanditRevolverService.afterKill(victim);
        // The pistols go at the death itself, not only in the end-of-tick sweep of online players: a holder who
        // dies by disconnecting has left that list before the sweep, and the Ragpicker would loot a pistol.
        // 手枪在死亡当下移除，而不只靠 tick 末对在线玩家的清扫：因断线而死的持有者在清扫前已离开该列表，拾荒者就能搜到手枪。
        SerialPistolGuardService.removeAll(victim);
    }

    private static void onRoundFinalized(World world, GameWorldComponent gameComponent) {
        if (world instanceof ServerWorld serverWorld) {
            DetectiveCaseService.clearRoundState(serverWorld);
            // The next round must not inherit this round's collision grace period.
            // 对局结束后清掉开局 tick，避免下一局开始前沿用上一局的保护时间。
            PlayerCollisionGraceWorldComponent.KEY.get(serverWorld).clearRoundState();
            clearRoundDevices(serverWorld);
            VeteranBlackoutService.clear(serverWorld);
            BlackoutSightService.clear(serverWorld);
            VeteranEconomyService.clearRoundState();
            BanditRevolverService.clearRoundState();
            // Per-player state is already reset: finalizeGame runs resetPlayer, and with it PlayerRoundReset, for
            // every player of this world just before it clears the role map and fires this event.
            // 单人状态此时已重置：finalizeGame 在清空身份表并触发本事件之前，已对本世界每名玩家执行 resetPlayer，
            // 也就执行了 PlayerRoundReset。
            restoreDoors(serverWorld);
        }
    }

    private static void onRoundInitialized(ServerWorld serverWorld, GameWorldComponent gameComponent) {
        restoreDoors(serverWorld);
        // Grace starts after Wathe initializes roles and the map, just before ACTIVE.
        // 该事件发生在 Wathe 完成角色/地图初始化、切换 ACTIVE 之前，正好作为本局保护期起点。
        PlayerCollisionGraceWorldComponent.KEY.get(serverWorld).markRoundStart(serverWorld.getTime());
        clearRoundDevices(serverWorld);
        // After the clear (it resets the per-round grant set): every tablet-eligible player gets one free tablet.
        // 必须在清理之后（清理会重置本局发放记录）：每名符合条件的玩家免费获得一台平板。
        TabletShopService.grantStarterTablets(serverWorld, gameComponent);
        // Every Impostor also gets one free pry tool for junction boxes. / 每名内鬼还免费获得一把撬接线箱的撬锁工具。
        ImpostorLockpickService.grantStarterLockpicks(serverWorld, gameComponent);
        // Every Bandit starts with one empty moddable revolver. / 每名强盗开局获得一把空的改装左轮。
        BanditRevolverService.grantStarterRevolvers(serverWorld, gameComponent);
        // Crime-scene snapshots are round state; clear before granting kits so a new round starts empty.
        // 案发快照属于单局状态；先清空再发放侦探道具，保证新一局从空白开始。
        DetectiveCaseService.clearRoundState(serverWorld);
        DetectiveCaseService.grantStarterKits(serverWorld);
        VeteranEconomyService.clearRoundState();
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            // A Waiter reveal left over from the previous round must not carry over.
            // 新一局初始化时清理上一局可能残留的服务员任务透视倒计时。
            WaiterTaskRevealService.reset(player);
            TimekeeperWatchComponent.KEY.get(player).reset();
        }
    }

    // Both edges: an aborted round or a restart must not carry tablet chat or suspects forward.
    // 回合首尾都清理，防止异常结束或重启把平板聊天或嫌疑人带入下一局。
    private static void clearRoundDevices(ServerWorld world) {
        MorphBodyDisguiseWorldComponent.KEY.get(world).clearRoundState();
        BomberTrapService.clearRoundState(world);
        EngineerCaptureDeviceService.clearRoundState(world);
        TabletStateService.clearRoundState(world);
    }

    // Restore breached doors before releasing control, also at the next start in case finalization was skipped.
    // 先放回被拆掉的门，再解除车门控制。开局时也执行，以免上局跳过收尾。
    private static void restoreDoors(ServerWorld world) {
        DoorBreachService.restoreAll(world);
        dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorDoorControlService.clear(world);
    }
}
