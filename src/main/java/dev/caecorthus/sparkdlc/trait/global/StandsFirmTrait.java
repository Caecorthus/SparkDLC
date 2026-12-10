package dev.caecorthus.sparkdlc.trait.global;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAudience;
import dev.caecorthus.sparkdlc.trait.api.TraitSelectionContext;
import dev.caecorthus.sparkdlc.trait.civilian.jester.JesterTrait;
import dev.doctor4t.wathe.api.Faction;
import net.minecraft.util.Identifier;

import java.util.Set;

/**
 * 立场坚定 / Stands firm: immune to damage dealt by your own faction. Falls out of the train and voodoo are not
 * player-to-player hits, so they still apply. Never rolls together with the Jester trait.
 * 立场坚定：免疫同阵营造成的伤害。坠落列车与巫毒魔法不是玩家直接伤害，因此仍然生效。与小丑词条互斥。
 */
public final class StandsFirmTrait implements Trait {
    public static final Identifier ID = SparkDLC.id("stands_firm");
    public static final int COLOR = 0xE0D8B0;

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public int color() {
        return COLOR;
    }

    /** Unique per round. 每局唯一。 */
    @Override
    public boolean uniquePerGame() {
        return true;
    }

    /**
     * Hidden trait: it never appears in the owner's trait list, so the holder cannot see it in the inventory bar.
     * 隐藏词条：不会出现在持有者的词条栏里。
     */
    @Override
    public boolean hiddenFromOwnerAtStart() {
        return true;
    }

    /**
     * Universal: its roll weight and the roles limited to universal traits treat it as one; {@link #canApply} keeps
     * neutral roles out.
     * 通用：抽取权重与“只拿通用词条”的身份都按通用词条对待；中立身份由 {@link #canApply} 排除。
     */
    @Override
    public TraitAudience audience() {
        return TraitAudience.UNIVERSAL;
    }

    /**
     * Never rolled by a role whose Wathe faction is NEUTRAL (owner 2026-12-04: "立场坚定现在不能给中立了"). The witch and
     * Jiahao factions are their own native Wathe factions, not NEUTRAL, so they still roll it. Only who may hold it
     * changes; the protection itself ({@link StandsFirmService}) does not.
     * Wathe 阵营为 NEUTRAL 的身份抽不到（所有者 2026-12-04：“立场坚定现在不能给中立了”）。魔女与家豪是各自独立的原生
     * Wathe 阵营而非 NEUTRAL，仍可抽到。只改变谁能持有；保护效果本身（{@link StandsFirmService}）不变。
     */
    @Override
    public boolean canApply(TraitSelectionContext context) {
        return Trait.super.canApply(context)
                && (context.role() == null || context.role().getFaction() != Faction.NEUTRAL);
    }

    /** Owner decision 2026-12-10: never paired with the Jester trait. / 所有者 2026-12-10 决定：永不与小丑词条同时获得。 */
    @Override
    public Set<Identifier> incompatibleTraits() {
        return Set.of(JesterTrait.ID);
    }
}
