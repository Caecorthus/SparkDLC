package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectDraw;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveWinService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.caecorthus.sparkdlc.trait.assignment.TraitAssignmentService;
import dev.caecorthus.sparkdlc.round.end.RoundEndClaims;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Mixin(value = MurderGameMode.class, remap = false)
public abstract class TraitAssignmentAndWinMixin {
    @Inject(method = "assignRolesAndGetKillerCount", at = @At("HEAD"))
    private static void sparkdlc$snapshotLockedRolePlayers(
            ServerWorld world,
            List<ServerPlayerEntity> players,
            GameWorldComponent gameComponent,
            CallbackInfoReturnable<Integer> cir,
            @Share("lockedRolePlayers") LocalRef<Set<UUID>> lockedRolePlayers
    ) {
        // Forced roles are consumed during selection, so record /forcerole targets first.
        // 强制身份会在抽选中被消耗，因此先记录 /forcerole 目标。
        ScoreboardRoleSelectorComponent selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
        Set<UUID> forced = new LinkedHashSet<>();
        for (List<UUID> forcedPlayers : selector.forcedRoles.values()) {
            forced.addAll(forcedPlayers);
        }
        lockedRolePlayers.set(forced);
    }

    @Inject(
            method = "assignRolesAndGetKillerCount",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/ScoreboardRoleSelectorComponent;assignCivilians(Lnet/minecraft/server/world/ServerWorld;Ldev/doctor4t/wathe/cca/GameWorldComponent;Ljava/util/List;)I",
                    shift = At.Shift.AFTER
            )
    )
    private static void sparkdlc$planTraitsBeforeRoleAssigned(
            ServerWorld world,
            List<ServerPlayerEntity> players,
            GameWorldComponent gameComponent,
            CallbackInfoReturnable<Integer> cir,
            @Local(ordinal = 0) int killerCount,
            @Share("lockedRolePlayers") LocalRef<Set<UUID>> lockedRolePlayers,
            @Share("traitPlan") LocalRef<TraitAssignmentService.RoundPlan> traitPlan
    ) {
        // Every role is picked but none announced: Conscience compensation must convert its civilian here, before
        // RoleAssigned hands out kits and Wathe records role history.
        // 身份已全部选定但尚未公布：善良补偿必须在此转换好人，早于 RoleAssigned 发放道具与 Wathe 记录身份历史。
        if (DrawPreview.isPreviewing()) {
            // Only a dual deal offering a pick rolls traits at the real start. The other previews keep their plan
            // without committing it or consuming pending locks.
            // 只有确实提供选择的双选局在真正开局时抽词条。其余预抽保留方案，不提交，也不消耗待生效锁定。
            if (DrawPreview.plansTraits() && !DualSelectDraw.prepareOffers(world, gameComponent, players)) {
                DrawPreview.keepPlannedTraits(TraitAssignmentService.planAhead(
                        world, gameComponent, players, killerCount, lockedRolePlayers.get()));
            }
            return;
        }
        LastStandService.clearRoundState(world);
        // A fixed boarding or self-select opening already settled compensation and traits.
        // 无抉择的登车和自选开场已经确定了补偿与词条。
        PlannedRoundTraits pinned = SelfSelectService.takePinnedTraits(world);
        if (pinned == null) {
            pinned = DualSelectService.takePinnedTraits(world, gameComponent, players, lockedRolePlayers.get());
        }
        traitPlan.set(pinned != null
                ? TraitAssignmentService.planFromPinned(world, gameComponent, players, killerCount, pinned)
                : TraitAssignmentService.planBeforeRoleAssigned(
                        world,
                        gameComponent,
                        players,
                        killerCount,
                        lockedRolePlayers.get()
                ));
    }

    @Inject(method = "assignRolesAndGetKillerCount", at = @At("RETURN"), cancellable = true)
    private static void sparkdlc$applyTraitsBeforeWelcome(
            ServerWorld world,
            List<ServerPlayerEntity> players,
            GameWorldComponent gameComponent,
            CallbackInfoReturnable<Integer> cir,
            @Share("traitPlan") LocalRef<TraitAssignmentService.RoundPlan> traitPlan
    ) {
        if (DrawPreview.isPreviewing()) {
            return;
        }
        cir.setReturnValue(TraitAssignmentService.applyAfterRoleAssigned(world, gameComponent, players, traitPlan.get()));
    }

    @Inject(method = "tickServerGameLoop", at = @At("RETURN"))
    private void sparkdlc$selfRealizeUnsupportedImpostors(
            ServerWorld serverWorld,
            GameWorldComponent gameWorldComponent,
            CallbackInfo ci
    ) {
        // Run after other win-condition hooks so neutral blockers can keep the round alive first.
        // 在其他胜利判定钩子之后运行，让中立阻塞者先正常阻止回合结束。
        EffectiveWinService.killUnsupportedImpostorsIfNoRealKillers(serverWorld, gameWorldComponent);
    }

    @ModifyVariable(
            method = "tickServerGameLoop",
            at = @At(
                    value = "FIELD",
                    target = "Ldev/doctor4t/wathe/api/event/CheckWinCondition;EVENT:Lnet/fabricmc/fabric/api/event/Event;",
                    opcode = Opcodes.GETSTATIC
            ),
            ordinal = 0
    )
    private GameFunctions.WinStatus sparkdlc$resolveFinalMomentTimeout(
            GameFunctions.WinStatus winStatus,
            ServerWorld serverWorld,
            GameWorldComponent gameWorldComponent
    ) {
        // Rewrite Wathe's TIME before any listener sees it, and before the null-result fallback reuses it.
        // 在任何监听器看到之前改写 wathe 的 TIME，也覆盖监听器全返回 null 时沿用的本地状态。
        return LastStandFinalMomentService.resolveFinalMomentTimeout(serverWorld, gameWorldComponent, winStatus);
    }

    @Redirect(
            method = "tickServerGameLoop",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/GameWorldComponent;isInnocent(Lnet/minecraft/entity/player/PlayerEntity;)Z"
            )
    )
    private boolean sparkdlc$useEffectiveCivilianForKillerWin(
            GameWorldComponent gameWorldComponent,
            PlayerEntity player
    ) {
        // Wathe 原版这里按角色原始 isInnocent() 判断“是否仍有好人存活”。
        // 内鬼的原始职业虽然是好人，但有效阵营已经翻转为杀手；如果继续使用
        // 原始判断，最后一名普通好人死亡后仍会被内鬼挡住 KILLERS 状态，
        // 进而无法触发 NoellesRoles 的双影谢幕入口。
        // 这里仅替换 MurderGameMode 的杀手胜利计算，不改变 GameWorldComponent
        // 的全局 isInnocent() 行为，避免影响其他仍依赖原始职业阵营的逻辑。
        // Settlement-excluded roles (raw role, e.g. the Black Raven) never keep the civilian
        // side alive, so Wathe's killer-win count reads as if they were not in the round.
        // 结算排除身份（按原始身份判断，如黑羽鸦）永远不算存活好人，
        // 使 wathe 的杀手胜利统计与该玩家不在本局时一致。
        return !SettlementExclusions.isExcluded(gameWorldComponent, player.getUuid())
                && EffectiveTraitService.isEffectiveCivilian(player, gameWorldComponent);
    }

    @Inject(
            method = "tickServerGameLoop",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/api/event/CheckWinCondition;checkWin(Lnet/minecraft/server/world/ServerWorld;Ldev/doctor4t/wathe/cca/GameWorldComponent;Ldev/doctor4t/wathe/game/GameFunctions$WinStatus;)Ldev/doctor4t/wathe/api/event/CheckWinCondition$WinResult;"
            ),
            cancellable = true,
            locals = LocalCapture.CAPTURE_FAILHARD
    )
    private void sparkdlc$startFinalMomentBeforeWinConditionHooks(
            ServerWorld serverWorld,
            GameWorldComponent gameWorldComponent,
            CallbackInfo ci,
            GameFunctions.WinStatus winStatus,
            ServerPlayerEntity neutralWinner,
            boolean civilianAlive
    ) {
        // Start Final Moment before earlier neutral blockers, such as NoellesRoles Jester Moment, can short-circuit the event chain.
        // 在 NoellesRoles 小丑时刻等更早的中立阻塞者截断胜利事件前，先启动背水一战终局时刻。
        if (LastStandFinalMomentService.triggerFinalMomentIfEligible(serverWorld, gameWorldComponent, winStatus)) {
            ci.cancel();
        }
    }

    @Inject(
            method = "tickServerGameLoop",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/api/event/GameEvents$OnWinDetermined;onWinDetermined(Lnet/minecraft/server/world/ServerWorld;Ldev/doctor4t/wathe/cca/GameWorldComponent;Ldev/doctor4t/wathe/game/GameFunctions$WinStatus;Lnet/minecraft/server/network/ServerPlayerEntity;)V"
            ),
            cancellable = true,
            locals = LocalCapture.CAPTURE_FAILHARD
    )
    private void sparkdlc$cancelPendingLastStandRoundEnd(
            ServerWorld serverWorld,
            GameWorldComponent gameWorldComponent,
            CallbackInfo ci,
            GameFunctions.WinStatus winStatus,
            ServerPlayerEntity neutralWinner,
            boolean civilianAlive,
            CheckWinCondition.WinResult eventResult
    ) {
        // Cancel before Wathe announces and stores a winner; event ordering may already have skipped our blocker.
        // 在 wathe 宣布并写入胜利者前取消；事件顺序可能已经跳过了亡命徒阻止器。
        // A sequence that owns the round's end (RoundEndClaims, the Priest's time acceleration) is not vetoed by a
        // pending Last Stand or a Final Moment Loose End; a registered veto (the Priest's chant before that) is asked
        // here too, with the final result every listener agreed on.
        // 接管了对局结束的流程（RoundEndClaims，神父的时间加速）不会被背水一战的待复活或终局亡命徒否决；已注册的否决规则
        // （此前的神父咏诵）也在这里以所有监听器得出的最终结果被询问。
        boolean owned = RoundEndClaims.isOwned(serverWorld);
        boolean vetoed = RoundEndClaims.vetoes(serverWorld, gameWorldComponent, winStatus);
        if (vetoed || !owned
                && (LastStandService.shouldCancelRoundEndFinalization(LastStandService.hasPendingInWorld(serverWorld))
                || LastStandFinalMomentService.shouldCancelRoundEndFinalization(serverWorld, gameWorldComponent, winStatus))) {
            EffectiveWinService.killUnsupportedImpostorsIfNoRealKillers(serverWorld, gameWorldComponent);
            ci.cancel();
        }
    }
}
