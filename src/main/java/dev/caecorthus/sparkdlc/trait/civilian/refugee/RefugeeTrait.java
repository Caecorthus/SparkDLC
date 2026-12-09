package dev.caecorthus.sparkdlc.trait.civilian.refugee;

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
 * Hidden civilian trait (StarRailExpress' 难民): the first death only sinks the player for two minutes, and the revival
 * comes back as the neutral Lone Walker, which opens the Lone Walker Moment. Never told to its holder. It shares Last
 * Stand's eligibility (an original civilian, at least {@link #MIN_THREAT_PLAYERS} threat players), never appears next
 * to Last Stand, and never rolls while the Lone Walker role is switched off in the role list: that toggle is the switch
 * of the whole feature. The queue, the revival and the Moment live in {@code role.neutral.lonewalker}.
 * 隐藏平民词条（StarRailExpress 的难民）：第一次死亡只让玩家沉下去两分钟，复活后化为中立的孤行者并开启孤行者时刻。从不告知
 * 持有者。资格与背水一战相同（原始平民、至少 {@link #MIN_THREAT_PLAYERS} 名威胁玩家），从不与背水一战同时出现；孤行者职业在
 * 职业列表中被关闭时也不会抽到：那个开关就是整个功能的开关。队列、复活与时刻在 {@code role.neutral.lonewalker}。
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
     * Last Stand's hidden-civilian eligibility with three threats, and the Lone Walker enabled in the role list.
     * 背水一战的隐藏平民资格（三名威胁），且孤行者在职业列表中已启用。
     */
    public static boolean canSelectRefugee(@Nullable Role role, @Nullable GameWorldComponent gameComponent) {
        return gameComponent != null
                && LastStandTrait.canSelectHiddenCivilianTrait(role, gameComponent, MIN_THREAT_PLAYERS)
                && gameComponent.isRoleEnabled(SparkDlcRoleRegistry.loneWalker());
    }
}
