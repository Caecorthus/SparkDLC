package dev.caecorthus.sparkdlc.event;

import dev.caecorthus.sparkdlc.component.PerfumerPlayerComponent;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCasePlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.noisemaker.NoisemakerGlowTargetComponent;
import dev.caecorthus.sparkdlc.role.civilian.noisemaker.NoisemakerGlowUserComponent;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistSkillService;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodChaseRuntime;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumTargetComponent;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumUserComponent;
import dev.caecorthus.sparkdlc.role.civilian.reporter.ReporterCommunicationComponent;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryComponent;
import dev.caecorthus.sparkdlc.role.civilian.timekeeper.TimekeeperWatchComponent;
import dev.caecorthus.sparkdlc.role.killer.assassin.AssassinGuessService;
import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderVodkaStaminaService;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardShieldService;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopAbilityService;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterSniffService;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerCaptureDeviceService;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotService;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorSkillService;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphlingService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyBalloonService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerSkillService;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomBackpackService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.toxicologist.ToxicologistAntidoteService;
import dev.caecorthus.sparkdlc.role.civilian.toxicologist.ToxicologistBluePassiveService;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeService;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSuperCurseService;
import dev.caecorthus.sparkdlc.role.civilian.waiter.WaiterTaskRevealService;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithLifecycle;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionFeatureService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.ObjLongConsumer;
import java.util.function.Predicate;

/**
 * Per-player cleanup on death, Wathe reset and round finalization. The two ResetPlayer listeners must stay apart:
 * {@link RoleKitEvents} registers {@link #reset} for role kits before {@link RoleEvents} registers {@link #resetOwnRoles}.
 * 死亡、Wathe 重置与回合结束时的单人清理。两个 ResetPlayer 监听器必须分开：{@link RoleKitEvents} 先为职业套件注册
 * {@link #reset}，{@link RoleEvents} 再为自有职业注册 {@link #resetOwnRoles}。
 *
 * <p>Wathe's ResetPlayer fires after the player's inventory and effects are cleared, never on death:
 * in baseInitialize at round start (before any RoleAssigned, so role setup is never wiped); in resetPlayer, which
 * finalizeGame runs for every player of the game world, spectators included, before it clears the role map and fires
 * ON_FINISH_FINALIZE; and in resetPlayer from serverTick while no game runs (non-creative players inside the play area,
 * spectators without the bypass permission). The Vendetta also calls resetPlayer for a disconnected bound killer.
 * No role-kit reset step branches on the role map or the game status, so it does the same at round start, round end
 * and in the lobby.</p>
 * <p>Wathe 的 ResetPlayer 在清空玩家物品栏与效果之后触发，死亡时不会触发：开局 baseInitialize
 * （早于任何 RoleAssigned，因此不会抹掉身份分配的设置）；finalizeGame 在清空身份表并触发 ON_FINISH_FINALIZE 之前，
 * 对游戏世界的每名玩家（含旁观者）调用的 resetPlayer；以及非对局期间 serverTick 调用的 resetPlayer（游戏区域内的非创造模式玩家、
 * 没有绕过权限的旁观者）。仇杀客功能也会对掉线的复仇绑定杀手调用 resetPlayer。职业套件重置没有任何一步依据身份表或对局状态分支，
 * 因此开局、终局与大厅中的效果完全相同。</p>
 */
public final class PlayerRoundReset {
    private PlayerRoundReset() {
    }

    /**
     * Every assignment, including the same role again. Wathe passes a PlayerEntity here, not just server players.
     * 每次分配都清理，包括再次分到同一职业。Wathe 在此传入 PlayerEntity，不限于服务端玩家。
     */
    public static void registerAssignmentAndReset(Consumer<PlayerEntity> clear) {
        RoleAssigned.EVENT.register((player, role) -> clear.accept(player));
        ResetPlayer.EVENT.register(clear::accept);
    }

    /**
     * Server assignments end the previous use before starting the incoming role's timer. A lobby reset only clears.
     * 服务端分配职业时先结束上次使用，再为新职业启动计时。大厅重置只清理，不启动计时。
     */
    public static void registerOpeningCooldown(ResetPlayer clear, Predicate<@Nullable Role> matches, int openingTicks,
                                               ObjLongConsumer<ServerPlayerEntity> setReadyTick) {
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity owner) {
                clear.onReset(owner);
                if (matches.test(role)) {
                    setReadyTick.accept(owner, owner.getWorld().getTime() + openingTicks);
                }
            }
        });
        ResetPlayer.EVENT.register(clear);
    }

    /**
     * Each feature registers its own pair in listener order. Reset includes the lobby; finalization visits everyone
     * in the event's server world, spectators included.
     * 各功能按监听顺序分别注册一对回调。重置也在大厅触发；终局清理遍历事件所在服务端世界的所有玩家，包括旁观者。
     */
    public static void registerResetAndFinalize(ResetPlayer cleanup) {
        ResetPlayer.EVENT.register(cleanup);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                    cleanup.onReset(player);
                }
            }
        });
    }

    public static void reset(ServerPlayerEntity player) {
        // The steps are independent but for one rule: Undercover puts the saved armour back before Coroner sweeps its
        // temporary grants from every slot, so nothing put back can outlive the sweep.
        // 各步骤互不依赖，只有一条顺序约束：卧底先把保存的护甲穿回去，验尸官再从所有槽位清走临时装备，
        // 这样穿回去的东西不会躲过清理。
        NoisemakerGlowUserComponent.KEY.get(player).reset();
        NoisemakerGlowTargetComponent.KEY.get(player).reset();
        PhantomBackpackService.clearPlayer(player);
        ProfessorSerumUserComponent.KEY.get(player).reset();
        ProfessorSerumTargetComponent.KEY.get(player).reset();
        ReporterCommunicationComponent.KEY.get(player).reset();
        WaiterTaskRevealService.reset(player);
        UndercoverService.reset(player);
        TimekeeperWatchComponent.KEY.get(player).reset();
        DetectiveCasePlayerComponent.KEY.get(player).clearAll();
        DemonHunterSniffService.clearPlayer(player);
        VultureSuperCurseService.clearPlayer(player);
        CorruptCopAbilityService.reset(player);
        CoronerService.clearPlayer(player);
        EngineerCaptureDeviceService.clearPlayer(player);
        MorphlingService.reset(player);
        ToxicologistAntidoteService.clearPlayer(player);
        ToxicologistBluePassiveService.clearPlayer(player);
        VeteranKnifeService.reset(player);
        BodyguardShieldService.resetRound(player);
        PartyBalloonService.clearPlayer(player);
        PartygoerSkillService.reset(player);
        AssassinGuessService.reset(player);
        BartenderVodkaStaminaService.reset(player);
    }

    static void afterDeath(ServerPlayerEntity victim) {
        clearWeaponRuntime(victim);
        PigGodChaseRuntime.clear(victim, WitchPlayerComponent.KEY.get(victim));
        PerfumerPlayerComponent.KEY.get(victim).stopCologne();
        if (!SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
            clearLifeEffectsAndBindings(victim);
        }
        // The Orthopedist cooldown and Bone Setting are cleared for a Last Stand survivor too, as they always were;
        // the Exoskeleton is a worn item (since 2026-12-04), so the survivor simply keeps wearing it.
        // 背水一战存活者的骨科大夫冷却与正骨也照旧清除；外骨骼是穿着的物品（自 2026-12-04 起），存活者继续穿着即可。
        OrthopedistSkillService.clearPlayer(victim);
        if (!SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
            DominatorSkillService.clearPlayer(victim);
        }
    }

    static void resetOwnRoles(ServerPlayerEntity player) {
        clearWeaponRuntime(player);
        resetRoundComponents(player);
        // ResetPlayer fires after Wathe cleared the inventory: the stash is discarded, never re-inserted.
        // ResetPlayer 在 Wathe 清空物品栏之后触发：原物品被丢弃，绝不重新放入。
        DominatorForcedShotService.discard(player);
        clearLifeEffectsAndBindings(player);
        clearRoundSkills(player);
        if (WraithStateService.isActive(player)) {
            // The traits observe active Wraith state while dispatching terminal trait removals.
            // 天赋功能分发终局天赋移除事件时必须仍能观察到激活的冤魂状态。
            SparkTraitsApi.clearWraithTraits(player, true);
        }
        WraithLifecycle.clearPlayer(player);
    }

    /**
     * A second pass after world cleanup: Fire Poker attribution is already clear, and forced shots are discarded
     * after the life effects, not before them as in ResetPlayer.
     * 世界清理后的第二轮：烧火棍击杀归因已清空，先清理本条命的效果，再丢弃强制开枪的暂存物品，与 ResetPlayer 的顺序相反。
     */
    static void onRoundFinalized(ServerPlayerEntity player) {
        WitchFactionFeatureService.clearPlayerRuntime(player);
        resetRoundComponents(player);
        clearLifeEffectsAndBindings(player);
        DominatorForcedShotService.discard(player);
        clearRoundSkills(player);
    }

    private static void clearWeaponRuntime(ServerPlayerEntity player) {
        WitchFactionFeatureService.clearPlayerRuntime(player);
        FirePokerFallAttributionService.clearPlayer(player);
    }

    private static void resetRoundComponents(ServerPlayerEntity player) {
        WitchPlayerComponent.KEY.get(player).clear();
        MagicianPlayerComponent.KEY.get(player).reset();
        PerfumerPlayerComponent.KEY.get(player).clear();
    }

    private static void clearLifeEffectsAndBindings(ServerPlayerEntity player) {
        // A Last Stand survivor keeps fear, the Otherworld state, cowardice and Brave (Dominator / Time
        // Stealer / Seeker precedent).
        // 背水一战存活者保留恐惧、里世界状态、怯懦与勇敢（支配者、窃时者、搜寻者先例）。
        SpecterFeatureService.clearLifeState(player);
        // A Last Stand survivor keeps the Medium cooldowns and 招魂 bindings (same precedent).
        // 背水一战存活者保留通灵师冷却与招魂绑定（同一先例）。
        MediumPlayerComponent.KEY.get(player).clear();
        // A dead 橘雪莉 loses her cooldowns, badge holders and reveals (same Last Stand precedent).
        // 死亡的橘雪莉失去冷却、徽章持有者与揭示（同一背水一战先例）。
        SherryComponent.KEY.get(player).clear();
    }

    private static void clearRoundSkills(ServerPlayerEntity player) {
        OrthopedistSkillService.clearPlayer(player);
        DominatorSkillService.clearPlayer(player);
        GuardianAngelFeatureService.clearRoundPlayer(player);
    }
}
