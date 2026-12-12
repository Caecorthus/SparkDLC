package dev.caecorthus.sparkdlc.trait.global;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAudience;
import dev.caecorthus.sparkdlc.trait.api.TraitSelectionContext;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Hidden global trait (StarRailExpress' 难民). At most one player across all factions can roll it each round.
 * Two minutes after death the holder returns as the neutral Lone Walker and opens the Lone Walker Moment.
 * The queue, revival and Moment live in {@code role.neutral.lonewalker}.
 * 全局隐藏词条（StarRailExpress 的难民），所有阵营每局合计最多一人抽到。持有者死亡两分钟后以中立的孤行者身份
 * 归来，开启孤行者时刻。队列、复活与时刻在 {@code role.neutral.lonewalker}。
 */
public final class RefugeeTrait implements Trait {
    public static final Identifier ID = SparkDLC.id("refugee");

    /** Rounds below this many threat players never roll the trait (Last Stand's count). / 威胁玩家少于此数的对局不抽取该词条（与背水一战同一计数）。 */
    public static final int MIN_THREAT_PLAYERS = 3;

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public int color() {
        // StarRailExpress's Refugee modifier colour. / StarRailExpress 难民修饰符的颜色。
        return 0x55FF55;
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
        return TraitAudience.UNIVERSAL;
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
     * Keep Last Stand's role exclusions and three-threat threshold. The Lone Walker toggle controls the whole feature.
     * 沿用背水一战的身份排除规则和三名威胁门槛，孤行者的职业开关控制整个功能。
     */
    public static boolean canSelectRefugee(@Nullable Role role, @Nullable GameWorldComponent gameComponent) {
        return LastStandTrait.canSelectHiddenComebackTrait(role, gameComponent, MIN_THREAT_PLAYERS)
                && gameComponent.isRoleEnabled(SparkDlcRoleRegistry.loneWalker());
    }
}
