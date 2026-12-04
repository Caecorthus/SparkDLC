package dev.caecorthus.sparkdlc.trait.civilian.laststand;

import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits;
import dev.caecorthus.sparkdlc.trait.global.CautiousTrait;
import dev.caecorthus.sparkdlc.trait.global.FastHandsTrait;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Exact active-trait loadout granted to a Last Stand Final Moment Loose End. Thrust and Second Strike are killer traits
 * the Loose End may use although it is no killer ({@code KillerTraitService.canUseOutlawKillerTrait}); Second Strike
 * joined on 2026-12-04 (owner).
 * 授予背水一战终局时刻亡命徒的精确词条组合。突刺与二次打击是杀手词条，亡命徒虽不是杀手也能使用
 * （{@code KillerTraitService.canUseOutlawKillerTrait}）；二次打击于 2026-12-04 加入（所有者）。
 */
final class FinalMomentOutlawLoadout {
    private static final List<Identifier> TARGET_TRAITS = List.of(
            LastStandTrait.ID,
            PoliceTraits.NIKO,
            PoliceTraits.HEAVY_ARTILLERY,
            FastHandsTrait.ID,
            PoliceTraits.FAST_RELOAD,
            CautiousTrait.ID,
            KillerTraits.THRUST,
            KillerTraits.SECOND_STRIKE
    );

    private FinalMomentOutlawLoadout() {
    }

    static List<Identifier> targetTraits() {
        return TARGET_TRAITS;
    }
}
