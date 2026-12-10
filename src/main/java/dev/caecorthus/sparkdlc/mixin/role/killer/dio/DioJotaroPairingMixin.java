package dev.caecorthus.sparkdlc.mixin.role.killer.dio;

import dev.caecorthus.sparkdlc.role.DioJotaroPairingService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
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
 * passes, the same place as {@code HunterOrthopedistPairingMixin} (whose injector runs first, by config order).
 * 迪奥 + 承太郎发牌的 Wathe 接缝：在 Wathe 发放平民之前、其杀手、警察与中立分配之后，与 {@code HunterOrthopedistPairingMixin}
 * 位置相同（按配置顺序，后者的注入先执行）。
 */
@Mixin(MurderGameMode.class)
public abstract class DioJotaroPairingMixin {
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
