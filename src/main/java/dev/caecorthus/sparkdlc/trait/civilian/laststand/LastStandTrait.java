package dev.caecorthus.sparkdlc.trait.civilian.laststand;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitAudience;
import dev.caecorthus.sparkdlc.trait.api.TraitSelectionContext;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hidden civilian trait that can turn one qualifying death into a delayed last stand.
 * 隐藏平民阵营天赋：在满足条件的一次死亡后，延迟触发一次背水一战。
 */
public final class LastStandTrait implements Trait {
    public static final Identifier ID = SparkDLC.id("last_stand");
    /**
     * Threat players (the killer team plus the witches' threats below) a round needs at the start before Last Stand
     * can be rolled: three since the owner's ruling of 2026-12-04, two before (the Jester still asks for two).
     * 开局时至少需要的威胁玩家（杀手阵营及下列魔女威胁身份）数，满足才可能抽到背水一战：所有者 2026-12-04 起为三名，
     * 此前为两名（小丑仍为两名）。
     */
    static final int MIN_THREAT_PLAYERS = 3;
    private static final Set<Identifier> ADDITIONAL_THREAT_ROLE_IDS = Set.of(
            Identifier.of("sparkdlc", "grand_witch"),
            Identifier.of("sparkdlc", "accomplice"),
            // The special accomplices share every Accomplice rule. / 特殊共犯沿用共犯的全部规则。
            Identifier.of("sparkdlc", "abyss_listener"),
            Identifier.of("sparkdlc", "potion_gunner"),
            Identifier.of("sparkdlc", "riftwalker"),
            // The Bewitched (魔化使) is an accomplice before promotion. / 魔化使是晋升前的共犯。
            Identifier.of("sparkdlc", "bewitched")
    );

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public int color() {
        return 0xFFFFFF;
    }

    @Override
    public boolean uniquePerGame() {
        return true;
    }

    @Override
    public boolean hiddenFromOwnerAtStart() {
        return true;
    }

    @Override
    public TraitAudience audience() {
        return TraitAudience.INNOCENT_ONLY;
    }

    @Override
    public boolean canApply(TraitSelectionContext context) {
        return Trait.super.canApply(context)
                && canSelectHiddenCivilianTrait(context.role(), context.gameComponent(), MIN_THREAT_PLAYERS);
    }

    /**
     * Shared eligibility of the hidden civilian comeback traits (Last Stand and Jester): an original civilian that is
     * not the Survival Master or settlement-excluded, with at least {@code minThreatPlayers} threat players at the
     * start (Last Stand {@link #MIN_THREAT_PLAYERS}, the Jester its own count).
     * 隐藏平民翻盘词条（背水一战与小丑）共用的资格：原始平民、非生存大师、非结算排除身份，且开局时至少有
     * {@code minThreatPlayers} 名威胁玩家（背水一战为 {@link #MIN_THREAT_PLAYERS}，小丑用它自己的人数）。
     */
    public static boolean canSelectHiddenCivilianTrait(Role role, GameWorldComponent gameComponent, int minThreatPlayers) {
        return role != null && role.getFaction() == Faction.CIVILIAN
                && canSelectHiddenComebackTrait(role, gameComponent, minThreatPlayers);
    }

    /**
     * Refugee shares the role exclusions and threat count, but can roll on any faction.
     * 难民沿用身份排除规则和威胁人数算法，阵营不限。
     */
    public static boolean canSelectHiddenComebackTrait(Role role, GameWorldComponent gameComponent, int minThreatPlayers) {
        return gameComponent != null
                && isHiddenComebackCandidate(role)
                && countLastStandThreatPlayers(
                        gameComponent.getAllKillerTeamPlayers(),
                        gameComponent.getRoles()
                ) >= minThreatPlayers;
    }

    static boolean canSelectLastStand(Role role, int killerTeamPlayerCount) {
        return isHiddenComebackCandidate(role) && role.getFaction() == Faction.CIVILIAN
                && killerTeamPlayerCount >= MIN_THREAT_PLAYERS;
    }

    /** Permanent role checks also known at lock time. / 锁定时即可判断的固定身份限制。 */
    public static boolean isHiddenComebackCandidate(Role role) {
        return role != null
                && role != WatheRoles.NO_ROLE
                && !role.identifier().equals(Noellesroles.SURVIVAL_MASTER_ID)
                && !isSettlementExcludedRole(role);
    }

    /**
     * Settlement-excluded roles (for example the Black Raven, owner decision 2026-10-21) never
     * count as living for settlement, so they can never hold Last Stand; command locks reject the pairing too.
     * 结算排除身份（如黑羽鸦，所有者 2026-10-21 决定）不计入结算存活，
     * 因此永远不能获得背水一战；命令锁定同样拒绝该组合。
     */
    public static boolean isSettlementExcludedRole(Role role) {
        return SettlementExclusions.isExcludedRole(role);
    }

    static int countLastStandThreatPlayers(
            Collection<UUID> nativeKillerPlayers,
            Map<UUID, Role> rolesByPlayer
    ) {
        // Preserve Wathe's native killer bucket and extend only Last Stand's local threshold.
        // 保留 Wathe 的原生杀手桶，只扩展背水一战自己的选取门槛。
        Set<UUID> threatPlayers = new HashSet<>(nativeKillerPlayers);
        rolesByPlayer.forEach((uuid, role) -> {
            if (ADDITIONAL_THREAT_ROLE_IDS.contains(role.identifier())) {
                threatPlayers.add(uuid);
            }
        });
        return threatPlayers.size();
    }

    @Override
    public void onAssigned(ServerPlayerEntity player, TraitAssignmentReason reason) {
        LastStandService.recordReturnPoint(player);
    }
}
