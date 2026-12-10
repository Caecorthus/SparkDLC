package dev.caecorthus.sparkdlc.role.witch.grandwitch;

import dev.caecorthus.sparkdlc.role.witch.accomplice.variant.AccompliceVariantRoundComponent;
import dev.caecorthus.sparkdlc.role.witch.accomplice.variant.AccompliceVariants;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.factor.WitchFactorService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/** Round lifecycle for the Grand Witch runtime, the Witch Factor and the special-accomplice ledger.
 * 大魔女运行态、魔女因子与特殊共犯账本的回合生命周期。 */
public final class GrandWitchFeatureService {
    private static boolean registered;

    private GrandWitchFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.register(WitchFactorService::afterKill);
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                WitchFactorService.onRoleChanged(serverPlayer);
            }
        });
        ResetPlayer.EVENT.register(player -> GrandWitchRuntimeComponent.KEY.get(player).clear());
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                // Roles are assigned before ON_FINISH_INITIALIZE, so a forced variant stays used even after its
                // role-map entry is later replaced (death into Wraith, then Curser).
                // 身份在 ON_FINISH_INITIALIZE 之前已分配；被强制指定的特殊共犯即使之后身份表条目被替换（死亡转亡灵再转诅咒者）
                // 仍视为已使用。
                AccompliceVariantRoundComponent.KEY.get(serverWorld).beginRound(AccompliceVariants.variants().stream()
                        .filter(role -> !game.getAllWithRole(role).isEmpty())
                        .toList());
                for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                    GrandWitchRuntimeComponent.KEY.get(player).clear();
                }
                WitchFactorService.beginRound(serverWorld, game.getAllPlayers().size());
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                WitchFactorService.clearRound(serverWorld);
                AccompliceVariantRoundComponent.KEY.get(serverWorld).clearRound();
                for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                    GrandWitchRuntimeComponent.KEY.get(player).clear();
                }
            }
        });
        // The Grand Witch moves in every time stop (owner 2026-12-09: "大魔女…在时间停止期间可以移动"), by her real role,
        // through the core's mover rule list. / 大魔女在任何时停中都能行动（所有者 2026-12-09：“大魔女…在时间停止期间可以移动”），
        // 按真实职业判定，经由核心的可行动规则列表。
        TimeStops.registerMoverRule((player, owner) -> WitchFactionRules.isGrandWitch(
                GameWorldComponent.KEY.get(player.getWorld()).getRole(player)));
    }
}
