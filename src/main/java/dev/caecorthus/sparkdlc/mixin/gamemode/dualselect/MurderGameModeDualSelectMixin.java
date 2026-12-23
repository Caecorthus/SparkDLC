package dev.caecorthus.sparkdlc.mixin.gamemode.dualselect;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.gamemode.OpeningLocks;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.RoleHistoryComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import dev.doctor4t.wathe.game.rotation.GameEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.UUID;

/**
 * The boarding seams in Wathe's role draw. In the real draw, the planned roles are dealt right after Wathe's forced
 * roles, so every later pass (factions, killers, the third faction, neutrals, pairings, civilians) finds those players
 * already seated, and RoleAssigned, role history, traits, the welcome, shops and letters all see the final role once.
 * In every preview draw ({@link DrawPreview}), the two hand-out steps inside the draw (RoleAssigned and role history)
 * are skipped.
 * 登车在 Wathe 身份抽取中的接缝。真正抽取时，计划的身份紧接 Wathe 的强制身份发放，之后的每一轮（阵营、杀手、第三方阵营、中立、
 * 配对、平民）都会发现这些玩家已有座位，RoleAssigned、身份历史、词条、欢迎词、商店与信件都只以最终身份处理一次。
 * 所有预览抽取（{@link DrawPreview}）都跳过抽取内部的两个发放步骤（RoleAssigned 与身份历史）。
 */
@Mixin(value = MurderGameMode.class, remap = false)
public abstract class MurderGameModeDualSelectMixin {
    // All HEAD snapshots must see the same queue as assignForcedRoles. / 所有 HEAD 快照必须与强制发牌读取同一份名单。
    @WrapMethod(method = "assignRolesAndGetKillerCount")
    private static int sparkdlc$drawWithOpeningLocks(ServerWorld world, List<ServerPlayerEntity> players,
                                                     GameWorldComponent game, Operation<Integer> original) {
        return OpeningLocks.draw(world, players, () -> original.call(world, players, game));
    }

    @WrapOperation(
            method = "assignRolesAndGetKillerCount",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/ScoreboardRoleSelectorComponent;assignForcedRoles(Lnet/minecraft/server/world/ServerWorld;Ldev/doctor4t/wathe/cca/GameWorldComponent;Ljava/util/List;)V"
            )
    )
    private static void sparkdlc$dealPickedRoles(ScoreboardRoleSelectorComponent selector, ServerWorld world,
                                                 GameWorldComponent game, List<ServerPlayerEntity> players,
                                                 Operation<Void> original) {
        DrawPreview.assignLobbyLocks(selector, world, game, players);
        original.call(selector, world, game, players);
        DualSelectService.dealPickedRoles(world, game, players);
    }

    @WrapOperation(
            method = "assignRolesAndGetKillerCount",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/api/event/RoleAssigned;assignRole(Lnet/minecraft/entity/player/PlayerEntity;Ldev/doctor4t/wathe/api/Role;)V"
            )
    )
    private static void sparkdlc$noRoleAssignedInPreview(RoleAssigned listeners, PlayerEntity player, Role role,
                                                         Operation<Void> original) {
        if (!DrawPreview.isPreviewing()) {
            original.call(listeners, player, role);
        }
    }

    @WrapOperation(
            method = "assignRolesAndGetKillerCount",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/RoleHistoryComponent;record(Ljava/util/UUID;Ldev/doctor4t/wathe/game/rotation/GameEntry;I)V"
            )
    )
    private static void sparkdlc$noRoleHistoryInPreview(RoleHistoryComponent history, UUID player, GameEntry entry,
                                                        int window, Operation<Void> original) {
        if (!DrawPreview.isPreviewing()) {
            original.call(history, player, entry, window);
        }
    }
}
