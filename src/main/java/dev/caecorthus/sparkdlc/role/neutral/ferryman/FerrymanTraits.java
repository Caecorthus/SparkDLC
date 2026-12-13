package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmTrait;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The two roles that always carry 立场坚定 (owner rule 2026-12-13): the Charon and every Lost Soul. The role → trait
 * rule covers the Charon at round start like every other role feature; a Lost Soul is only written mid-round, after the
 * round's trait planning has already run, so it is granted here whenever a soul rises.
 * 固定自带立场坚定的两个身份（所有者规则 2026-12-13）：卡戎与每一个迷失的灵魂。职业 → 词条规则和其他职业功能一样在开局覆盖
 * 卡戎；迷失的灵魂只在对局中途写入，那时本局的天赋规划早已跑完，因此在灵魂起身时在这里补上。
 */
public final class FerrymanTraits {
    private FerrymanTraits() {
    }

    /** Whether this role is a Lost Soul. / 该职业是否为迷失的灵魂。 */
    public static boolean isLostSoul(@Nullable Role role) {
        return role != null && SparkDlcRoles.LOST_SOUL_ID.equals(role.identifier());
    }

    /**
     * Makes sure the player holds 立场坚定, keeping every trait they already have. Runs without the three-slot cap, as a
     * mid-round runtime loadout does: the trait is fixed for these roles, not one of their draws.
     * 确保该玩家持有立场坚定，并保留他已有的全部词条。与局中运行时套装一样不套用三槽上限：这个身份是固定自带它，而不是抽到它。
     */
    public static void ensureStandsFirm(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(player);
        if (traits.hasActiveTrait(StandsFirmTrait.ID)) {
            return;
        }
        List<Identifier> ids = new ArrayList<>(traits.getActiveTraitIds());
        if (ids.contains(StandsFirmTrait.ID)) {
            return;
        }
        ids.add(StandsFirmTrait.ID);
        traits.replaceActiveTraitsForRuntime(ids, TraitAssignmentReason.INTERNAL);
    }
}
