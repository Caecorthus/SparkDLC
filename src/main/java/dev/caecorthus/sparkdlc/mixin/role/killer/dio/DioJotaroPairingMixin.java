package dev.caecorthus.sparkdlc.mixin.role.killer.dio;

import dev.caecorthus.sparkdlc.role.DioJotaroPairingService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Wathe seam of the Dio + Jotaro deal: right before Wathe seats the civilians, after its killer, police and neutral
 * passes, the same place as {@code HunterOrthopedistPairingMixin} (whose injector runs first, by config order). A
 * second injector, right before Wathe's forced-role pass, remembers who an admin forced to be Jotaro: that pass
 * empties the selector's list, and the pairing must tell such a Jotaro (kept even without a Dio) from one of a
 * dual-select plan whose Dio is gone (returned to the civilian pass).
 * 迪奥 + 承太郎发牌的 Wathe 接缝：在 Wathe 发放平民之前、其杀手、警察与中立分配之后，与 {@code HunterOrthopedistPairingMixin}
 * 位置相同（按配置顺序，后者的注入先执行）。第二个注入位于 Wathe 的强制身份步骤之前，记下被管理员强制指定为承太郎的玩家：该步骤会
 * 清空选择器的名单，而配对必须区分这样的承太郎（即使没有迪奥也保留）与迪奥已不在的双选方案中的承太郎（退回给平民分配）。
 */
@Mixin(MurderGameMode.class)
public abstract class DioJotaroPairingMixin {
    @Inject(
            method = "assignRolesAndGetKillerCount",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/ScoreboardRoleSelectorComponent;assignForcedRoles(Lnet/minecraft/server/world/ServerWorld;Ldev/doctor4t/wathe/cca/GameWorldComponent;Ljava/util/List;)V"
            )
    )
    private static void sparkdlc$rememberForcedJotaros(
            @NotNull ServerWorld world,
            @NotNull List<ServerPlayerEntity> players,
            GameWorldComponent gameComponent,
            CallbackInfoReturnable<Integer> cir
    ) {
        DioJotaroPairingService.rememberForcedJotaros(ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard()));
    }

    @Inject(
            method = "assignRolesAndGetKillerCount",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/ScoreboardRoleSelectorComponent;assignCivilians(Lnet/minecraft/server/world/ServerWorld;Ldev/doctor4t/wathe/cca/GameWorldComponent;Ljava/util/List;)I"
            )
    )
    private static void sparkdlc$pairDioJotaroBeforeCivilians(
            @NotNull ServerWorld world,
            @NotNull List<ServerPlayerEntity> players,
            GameWorldComponent gameComponent,
            CallbackInfoReturnable<Integer> cir
    ) {
        DioJotaroPairingService.ensurePairBeforeCivilians(world, gameComponent, players);
    }
}
