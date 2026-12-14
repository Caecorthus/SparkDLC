package dev.caecorthus.sparkdlc.mixin.gamemode.selfselect;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * The self-select seam in Wathe's role draw: at the real start of a round whose opening is over, every participant's
 * final role is dealt right after Wathe's forced roles, so every later pass (factions, killers, the third faction,
 * neutrals, pairings, civilians) finds those players already seated, and RoleAssigned, role history, traits, the
 * welcome, shops and letters all see the final role once. The preview draw's skipped hand-out steps are the shared
 * ones of {@code MurderGameModeDualSelectMixin} (they read the one preview flag).
 * 自选在 Wathe 身份抽取中的接缝：在开局阶段已结束的对局真正开局时，每名参与者的最终身份紧接 Wathe 的强制身份发放，之后的每一轮
 * （阵营、杀手、第三方阵营、中立、配对、平民）都会发现这些玩家已有座位，RoleAssigned、身份历史、词条、欢迎词、商店与信件都只以
 * 最终身份处理一次。预览抽取时跳过的发放步骤与 {@code MurderGameModeDualSelectMixin} 共用（它们读取同一个预览标记）。
 */
@Mixin(value = MurderGameMode.class, remap = false)
public abstract class MurderGameModeSelfSelectMixin {
    @WrapOperation(
            method = "assignRolesAndGetKillerCount",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/ScoreboardRoleSelectorComponent;assignForcedRoles(Lnet/minecraft/server/world/ServerWorld;Ldev/doctor4t/wathe/cca/GameWorldComponent;Ljava/util/List;)V"
            )
    )
    private static void sparkdlc$dealSelfSelectedRoles(ScoreboardRoleSelectorComponent selector, ServerWorld world,
                                                       GameWorldComponent game, List<ServerPlayerEntity> players,
                                                       Operation<Void> original) {
        original.call(selector, world, game, players);
        SelfSelectService.dealFinalRoles(world, game, players);
    }
}
