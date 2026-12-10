package dev.caecorthus.sparkdlc.trait.civilian.jester;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAudience;
import dev.caecorthus.sparkdlc.trait.api.TraitSelectionContext;
import dev.caecorthus.sparkdlc.trait.civilian.impostor.ImpostorTrait;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmTrait;
import net.minecraft.util.Identifier;

import java.util.Set;

/**
 * Hidden civilian trait that turns one qualifying good-player gunshot into NoellesRoles' real Jester. It is invisible
 * to its owner at start, unique per game, incompatible with Last Stand, Impostor and Stands Firm, and uses Last
 * Stand's eligibility gate (with its own threat count, {@link #MIN_THREAT_PLAYERS}) and roll weight. Until triggered
 * it keeps its original civilian alignment.
 * 隐藏平民天赋：被好人用枪击中时转化为 NoellesRoles 的真正小丑。开局对本人隐藏、每局唯一、与背水一战、内鬼和立场坚定
 * 互斥，并沿用背水一战的资格门槛（威胁人数用自己的 {@link #MIN_THREAT_PLAYERS}）与抽取权重。触发前保持原本的好人阵营。
 */
public final class JesterTrait implements Trait {
    public static final Identifier ID = SparkDLC.id("jester");
    /**
     * Threat players a round needs at the start before the Jester trait can be rolled; still two after Last Stand
     * went to three (owner 2026-12-04 named only Last Stand).
     * 开局时至少需要的威胁玩家数，满足才可能抽到小丑词条；背水一战改为三名后这里仍为两名（所有者 2026-12-04 只改了背水一战）。
     */
    static final int MIN_THREAT_PLAYERS = 2;
    /** Same color as NoellesRoles' Jester role. / 与 NoellesRoles 小丑职业相同的颜色。 */
    private static final int COLOR = 0xF8C8DC;

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public int color() {
        return COLOR;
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

    /**
     * Stands Firm is here by the owner's ruling of 2026-12-10 ("小丑与立场坚定词条现在冲突"): both answer the same
     * shot, a fellow civilian's gun, one by refusing it and the other by turning on it. The rule is read from either
     * side ({@code TraitRules.areIncompatible}), so it is declared once, here.
     * 立场坚定按所有者 2026-12-10 的裁定加入（“小丑与立场坚定词条现在冲突”）：两者回应的是同一枪（同为好人的开枪），
     * 一个把它挡掉，一个靠它转变。互斥从任意一方读取（{@code TraitRules.areIncompatible}），因此只在这里声明一次。
     */
    @Override
    public Set<Identifier> incompatibleTraits() {
        return Set.of(LastStandTrait.ID, ImpostorTrait.ID, StandsFirmTrait.ID);
    }

    @Override
    public boolean canApply(TraitSelectionContext context) {
        return Trait.super.canApply(context)
                && LastStandTrait.canSelectHiddenCivilianTrait(context.role(), context.gameComponent(), MIN_THREAT_PLAYERS);
    }
}
