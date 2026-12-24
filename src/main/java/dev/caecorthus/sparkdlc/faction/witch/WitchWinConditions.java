package dev.caecorthus.sparkdlc.faction.witch;

import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.faction.api.FactionWinContext;
import dev.caecorthus.sparkdlc.faction.api.FactionWinResult;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.compat.noellesroles.ShadowJesterShowdownBridge;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenSettlement;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesFactions;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;


/**
 * Custom Witch faction round-end rules for the faction core.
 * 魔女阵营的自定义结算规则，由阵营核心统一接入回合结束流程。
 */
public final class WitchWinConditions {
    private WitchWinConditions() {
    }

    public static FactionWinResult checkWin(FactionWinContext context) {
        WinSnapshot snapshot = snapshot(context);
        ShadowShowdownAction shadowShowdownAction = shadowShowdownAction(
                snapshot.livingWitchCount(),
                snapshot.livingAlliedShadowJesterCount(),
                snapshot.livingOtherPlayerCount(),
                snapshot.shadowShowdownActive()
        );
        if (shadowShowdownAction == ShadowShowdownAction.TRIGGER_AND_BLOCK) {
            ShadowJesterShowdownBridge.activateShowdown(context.world(), snapshot.boundShadowJesters());
            return FactionWinResult.block();
        }
        if (shadowShowdownAction == ShadowShowdownAction.BLOCK) {
            return FactionWinResult.block();
        }

        return switch (winAction(snapshot.livingPlayerCount(), snapshot.livingWitchCount(), context.currentStatus())) {
            case FACTION_WIN -> FactionWinResult.factionWin(context.factionId());
            case BLOCK -> FactionWinResult.block();
            case NONE -> FactionWinResult.none();
        };
    }

    public static WinAction winAction(
            int livingPlayerCount,
            int livingWitchCount,
            GameFunctions.WinStatus currentStatus
    ) {
        if (livingWitchCount > 0 && livingWitchCount == livingPlayerCount) {
            return WinAction.FACTION_WIN;
        }
        if (livingWitchCount > 0
                && (currentStatus == GameFunctions.WinStatus.KILLERS
                || currentStatus == GameFunctions.WinStatus.PASSENGERS)) {
            return WinAction.BLOCK;
        }
        return WinAction.NONE;
    }

    public static ShadowShowdownAction shadowShowdownAction(
            int livingWitchCount,
            int livingAlliedShadowJesterCount,
            int livingOtherPlayerCount,
            boolean shadowShowdownActive
    ) {
        if (livingWitchCount <= 0 || livingAlliedShadowJesterCount <= 0 || livingOtherPlayerCount > 0) {
            return ShadowShowdownAction.NONE;
        }
        if (shadowShowdownActive) {
            return ShadowShowdownAction.BLOCK;
        }
        return ShadowShowdownAction.TRIGGER_AND_BLOCK;
    }

    static boolean countsAsShadowShowdownOther(boolean lastStandTriggeredThisRound) {
        return !lastStandTriggeredThisRound;
    }

    public static boolean shouldBlockShadowJesterShowdownNeutralWin(ServerWorld world, GameWorldComponent gameComponent) {
        if (world == null || gameComponent == null) {
            return false;
        }
        return shouldBlockShadowJesterShowdownNeutralWin(
                livingWitchCount(world, gameComponent),
                livingLastStandOutlawCount(world)
        );
    }

    static boolean shouldBlockShadowJesterShowdownNeutralWin(int livingWitchCount, int livingLastStandOutlawCount) {
        return livingWitchCount > 0 || livingLastStandOutlawCount > 0;
    }

    private static WinSnapshot snapshot(FactionWinContext context) {
        int livingPlayerCount = 0;
        int livingWitchCount = 0;
        int livingNativeKillerCount = 0;
        int livingAlliedShadowJesterCount = 0;
        int livingOtherPlayerCount = 0;
        boolean shadowShowdownActive = false;
        List<ServerPlayerEntity> boundShadowJesters = new ArrayList<>();

        for (ServerPlayerEntity player : context.world().getPlayers()) {
            // D1: a dormant Fiend counts as not alive for the Witch win and the showdown gate.
            // D1：休眠魔人在魔女胜利与双影谢幕门槛中视为不存活。
            if (!GameFunctions.isPlayerPlayingAndAlive(player) || FiendParticipation.isDormantFiend(player)) {
                continue;
            }
            // Plan v2 §3.3: the Black Raven never counts as alive for settlement (Witch win and showdown gate alike).
            // 计划 v2 §3.3：黑羽鸦在结算中永不算存活（魔女胜利与双影谢幕门槛均如此）。
            if (BlackRavenSettlement.isExcluded(player)) {
                continue;
            }
            livingPlayerCount++;
            Role role = context.gameComponent().getRole(player);
            if (countsAsWitch(role, player, context.gameComponent())) {
                livingWitchCount++;
            } else if (NoellesRoleIds.isShadowJester(role) && ShadowJesterShowdownBridge.isAllied(player)) {
                livingAlliedShadowJesterCount++;
                boundShadowJesters.add(player);
                shadowShowdownActive = shadowShowdownActive || ShadowJesterShowdownBridge.isShowdownActive(player);
            } else if (role != null && role.canUseKiller()) {
                livingNativeKillerCount++;
            } else if (countsAsShadowShowdownOther(
                    SparkTraitsApi.hasLastStandTriggeredThisRound(context.world(), player.getUuid())
            )) {
                // Last Stand survivors already paid a death for Shadow Jester showdown gating only.
                // 触发过背水一战的好人只在双影谢幕门槛里视作已经死过，不改变其他结算。
                livingOtherPlayerCount++;
            }
        }

        return new WinSnapshot(
                livingPlayerCount,
                livingWitchCount,
                livingNativeKillerCount,
                livingAlliedShadowJesterCount,
                livingOtherPlayerCount,
                shadowShowdownActive,
                List.copyOf(boundShadowJesters)
        );
    }

    // A Witch pick keeps the faction alive for both settlement and the Shadow Jester showdown, not role abilities.
    // 选择魔女的双刃在结算和双影谢幕中都算存活魔女，但不获得魔女职业能力。
    private static boolean countsAsWitch(@Nullable Role role, ServerPlayerEntity player, GameWorldComponent game) {
        return WitchFactionRules.isWitchFactionMember(role)
                || SparkDlcFactions.WITCH.equals(RivalBladesFactions.chosenFaction(player, game));
    }

    private static int livingWitchCount(ServerWorld world, GameWorldComponent gameComponent) {
        int livingWitchCount = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (countsAsWitch(gameComponent.getRole(player), player, gameComponent)) {
                livingWitchCount++;
            }
        }
        return livingWitchCount;
    }

    private static int livingLastStandOutlawCount(ServerWorld world) {
        int livingLastStandOutlawCount = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            // Last Stand outlaws must be eliminated before Shadow Jester showdown can settle.
            // 触发过背水一战的亡命徒必须先被解决，双影谢幕才能结算。
            if (SparkTraitsApi.hasLastStandTriggeredThisRound(world, player.getUuid())) {
                livingLastStandOutlawCount++;
            }
        }
        return livingLastStandOutlawCount;
    }

    public enum WinAction {
        NONE,
        BLOCK,
        FACTION_WIN
    }

    public enum ShadowShowdownAction {
        NONE,
        TRIGGER_AND_BLOCK,
        BLOCK
    }

    private record WinSnapshot(
            int livingPlayerCount,
            int livingWitchCount,
            int livingNativeKillerCount,
            int livingAlliedShadowJesterCount,
            int livingOtherPlayerCount,
            boolean shadowShowdownActive,
            List<ServerPlayerEntity> boundShadowJesters
    ) {
    }
}
