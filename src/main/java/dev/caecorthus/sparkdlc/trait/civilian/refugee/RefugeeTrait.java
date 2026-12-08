package dev.caecorthus.sparkdlc.trait.civilian.refugee;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAudience;
import dev.caecorthus.sparkdlc.trait.api.TraitSelectionContext;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hidden civilian trait: the first death only sinks the player for two minutes, and the revival comes back as the
 * neutral Lone Walker. It never appears next to Last Stand, and only in rounds with at least three threat players,
 * because it ends in a one-against-everyone moment.
 * 隐藏平民词条：第一次死亡只是把玩家沉下去两分钟，复活后化为中立阵营的孤行者。它从不与背水一战同时出现，
 * 并且只在至少三名威胁玩家的对局里出现——它最终会演成一场一对所有人。
 */
public final class RefugeeTrait implements Trait {
    public static final Identifier ID = SparkDLC.id("refugee");

    /** Rounds below this many threat players never roll the trait. / 威胁玩家少于此数的对局不抽取该词条。 */
    public static final int MIN_THREAT_PLAYERS = 3;

    /**
     * The same additional threat roles Last Stand counts; the two traits share one threat denominator.
     * 与背水一战相同的额外威胁身份；两个词条共用同一个威胁分母。
     */
    private static final Set<Identifier> ADDITIONAL_THREAT_ROLE_IDS = Set.of(
            Identifier.of("sparkwitch", "grand_witch"),
            Identifier.of("sparkwitch", "accomplice"),
            Identifier.of("sparkwitch", "abyss_listener"),
            Identifier.of("sparkwitch", "potion_gunner"),
            Identifier.of("sparkwitch", "riftwalker"),
            Identifier.of("sparkwitch", "bewitched")
    );

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public int color() {
        return 0x8C6B4F;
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
    public Set<Identifier> incompatibleTraits() {
        return Set.of(LastStandTrait.ID);
    }

    @Override
    public boolean canApply(TraitSelectionContext context) {
        return Trait.super.canApply(context)
                && canSelectRefugee(context.role(), context.gameComponent());
    }

    /**
     * An ordinary civilian (not the Survival Master, not settlement-excluded) in a round with enough threats.
     * 普通平民（非生存大师、非结算排除身份），且对局里威胁玩家足够多。
     */
    public static boolean canSelectRefugee(@Nullable Role role, @Nullable GameWorldComponent gameComponent) {
        return role != null
                && gameComponent != null
                && role.getFaction() == Faction.CIVILIAN
                && !LastStandTrait.isSettlementExcludedRole(role)
                && countThreatPlayers(gameComponent) >= MIN_THREAT_PLAYERS;
    }

    /** Native killer team plus the SparkWitch roles that fight on its side. / 原生杀手阵营加上为其作战的 SparkWitch 身份。 */
    public static int countThreatPlayers(GameWorldComponent gameComponent) {
        Set<UUID> threatPlayers = new HashSet<>(gameComponent.getAllKillerTeamPlayers());
        Map<UUID, Role> rolesByPlayer = gameComponent.getRoles();
        rolesByPlayer.forEach((uuid, role) -> {
            if (role != null && ADDITIONAL_THREAT_ROLE_IDS.contains(role.identifier())) {
                threatPlayers.add(uuid);
            }
        });
        return threatPlayers.size();
    }
}
